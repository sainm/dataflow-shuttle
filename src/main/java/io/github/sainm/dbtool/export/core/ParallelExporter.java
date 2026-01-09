package io.github.sainm.dbtool.export.core;

import io.github.sainm.dbtool.datasource.DataSourceManager;
import io.github.sainm.dbtool.export.ExportOptions;
import io.github.sainm.dbtool.export.ExportResult;

import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import java.util.stream.*;

/**
 * Parallel exporter using Java 21 Virtual Threads and Structured Concurrency patterns.
 * Implements Strategy pattern for export strategies.
 */
public final class ParallelExporter {

    private final DataSourceManager dataSourceManager;
    private final StateRepository stateRepository;
    private final ExecutorService executor;
    private final ParallelConfig config;

    private ParallelExporter(Builder builder) {
        this.dataSourceManager = Objects.requireNonNull(builder.dataSourceManager);
        this.stateRepository = builder.stateRepository;
        this.config = builder.config;
        
        // Use Virtual Threads for I/O-bound export operations
        this.executor = config.useVirtualThreads()
            ? Executors.newVirtualThreadPerTaskExecutor()
            : Executors.newFixedThreadPool(config.parallelism());
    }

    public static Builder builder() {
        return new Builder();
    }

    // ==================== Parallel Export Operations ====================

    /**
     * Exports multiple tables in parallel.
     */
    public List<ExportResult> exportTables(
            List<String> tableNames,
            Function<String, ExportOptions> optionsProvider) {

        List<Callable<ExportResult>> tasks = tableNames.stream()
            .map(tableName -> (Callable<ExportResult>) () -> 
                exportSingleTable(tableName, optionsProvider.apply(tableName)))
            .toList();

        return executeParallel(tasks);
    }

    /**
     * Exports multiple tables with incremental support.
     */
    public List<ExportResult> exportTablesIncremental(
            List<TableExportConfig> configs,
            MetadataStore metadataStore) {

        List<Callable<ExportResult>> tasks = configs.stream()
            .map(cfg -> (Callable<ExportResult>) () -> {
                LocalDateTime since = metadataStore.getLastExportTime(cfg.tableName())
                    .orElse(LocalDateTime.of(1970, 1, 1, 0, 0));
                
                ExportPipeline pipeline = ExportPipeline.builder()
                    .dataSourceManager(dataSourceManager)
                    .stateRepository(stateRepository)
                    .build();

                ExportResult result = pipeline.executeIncremental(
                    cfg.tableName(), cfg.timestampColumn(), since, cfg.options());

                // Update metadata on success
                if (result.success()) {
                    metadataStore.save(MetadataStore.ExportMeta.builder()
                        .tableName(cfg.tableName())
                        .timestampColumn(cfg.timestampColumn())
                        .lastExportTime(LocalDateTime.now())
                        .rowCount(result.rowCount())
                        .checksum(result.checksum())
                        .outputFile(result.outputPath().toString())
                        .build());
                }

                return result;
            })
            .toList();

        return executeParallel(tasks);
    }

    /**
     * Exports with custom strategy.
     */
    public <T> List<T> exportWithStrategy(
            List<String> tableNames,
            ExportStrategy<T> strategy) {

        List<Callable<T>> tasks = tableNames.stream()
            .map(tableName -> (Callable<T>) () -> strategy.export(tableName, dataSourceManager))
            .toList();

        return executeParallelGeneric(tasks);
    }

    // ==================== Aggregation Operations ====================

    /**
     * Exports and aggregates results using a collector.
     */
    public <R, A> R exportAndCollect(
            List<String> tableNames,
            Function<String, ExportOptions> optionsProvider,
            Collector<ExportResult, A, R> collector) {

        return exportTables(tableNames, optionsProvider).stream()
            .collect(collector);
    }

    /**
     * Creates a summary of parallel export results.
     */
    public ExportSummary exportWithSummary(
            List<String> tableNames,
            Function<String, ExportOptions> optionsProvider) {

        List<ExportResult> results = exportTables(tableNames, optionsProvider);
        return ExportSummary.from(results);
    }

    // ==================== Execution ====================

    private ExportResult exportSingleTable(String tableName, ExportOptions options) {
        ExportPipeline pipeline = ExportPipeline.builder()
            .dataSourceManager(dataSourceManager)
            .stateRepository(stateRepository)
            .build();

        String sql = "SELECT * FROM " + tableName;
        if (options.whereClause() != null && !options.whereClause().isBlank()) {
            sql += " WHERE " + options.whereClause();
        }

        // Use reflection-free approach with pipeline
        return pipeline.executeIncremental(
            tableName, "id", LocalDateTime.of(1970, 1, 1, 0, 0), options);
    }

    private List<ExportResult> executeParallel(List<Callable<ExportResult>> tasks) {
        return executeParallelGeneric(tasks);
    }

    private <T> List<T> executeParallelGeneric(List<Callable<T>> tasks) {
        try {
            List<Future<T>> futures = executor.invokeAll(tasks, 
                config.timeout().toMillis(), TimeUnit.MILLISECONDS);

            return futures.stream()
                .map(this::getResult)
                .toList();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Parallel export interrupted", e);
        }
    }

    @SuppressWarnings("unchecked")
    private <T> T getResult(Future<T> future) {
        try {
            return future.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Export interrupted", e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException re) {
                throw re;
            }
            throw new RuntimeException("Export failed", cause);
        } catch (CancellationException e) {
            throw new RuntimeException("Export cancelled", e);
        }
    }

    /**
     * Shuts down the executor.
     */
    public void shutdown() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(60, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    // ==================== Supporting Types ====================

    /**
     * Configuration for table export.
     */
    public record TableExportConfig(
        String tableName,
        String timestampColumn,
        ExportOptions options
    ) {
        public static TableExportConfig of(String tableName, String timestampColumn, Path outputPath) {
            return new TableExportConfig(
                tableName,
                timestampColumn,
                ExportOptions.builder()
                    .outputPath(outputPath.resolve(tableName + ".csv"))
                    .build()
            );
        }
    }

    /**
     * Strategy interface for custom export logic.
     */
    @FunctionalInterface
    public interface ExportStrategy<T> {
        T export(String tableName, DataSourceManager dataSourceManager);
    }

    /**
     * Summary of parallel export results.
     */
    public record ExportSummary(
        int totalTables,
        int successCount,
        int failureCount,
        long totalRows,
        Duration totalDuration,
        List<String> failedTables,
        Map<String, String> errors
    ) {
        public static ExportSummary from(List<ExportResult> results) {
            int success = (int) results.stream().filter(ExportResult::success).count();
            int failure = results.size() - success;
            long rows = results.stream()
                .filter(ExportResult::success)
                .mapToLong(ExportResult::rowCount)
                .sum();
            Duration duration = results.stream()
                .map(ExportResult::duration)
                .reduce(Duration.ZERO, Duration::plus);

            List<String> failed = results.stream()
                .filter(r -> !r.success())
                .map(r -> r.outputPath() != null ? r.outputPath().toString() : "unknown")
                .toList();

            Map<String, String> errors = results.stream()
                .filter(r -> !r.success() && r.errorMessage() != null)
                .collect(Collectors.toMap(
                    r -> r.outputPath() != null ? r.outputPath().toString() : "unknown",
                    ExportResult::errorMessage,
                    (a, b) -> a
                ));

            return new ExportSummary(
                results.size(), success, failure, rows, duration, failed, errors
            );
        }

        public boolean allSuccessful() {
            return failureCount == 0;
        }

        public double successRate() {
            return totalTables > 0 ? (successCount * 100.0) / totalTables : 0.0;
        }
    }

    /**
     * Parallel export configuration.
     */
    public record ParallelConfig(
        int parallelism,
        boolean useVirtualThreads,
        Duration timeout
    ) {
        public static ParallelConfig defaults() {
            return new ParallelConfig(
                Runtime.getRuntime().availableProcessors(),
                true,
                Duration.ofHours(1)
            );
        }

        public static ParallelConfig withVirtualThreads() {
            return new ParallelConfig(Integer.MAX_VALUE, true, Duration.ofHours(1));
        }

        public static ParallelConfig withFixedThreads(int threads) {
            return new ParallelConfig(threads, false, Duration.ofHours(1));
        }
    }

    // ==================== Builder ====================

    public static class Builder {
        private DataSourceManager dataSourceManager;
        private StateRepository stateRepository;
        private ParallelConfig config = ParallelConfig.defaults();

        public Builder dataSourceManager(DataSourceManager dataSourceManager) {
            this.dataSourceManager = dataSourceManager;
            return this;
        }

        public Builder stateRepository(StateRepository stateRepository) {
            this.stateRepository = stateRepository;
            return this;
        }

        public Builder config(ParallelConfig config) {
            this.config = config;
            return this;
        }

        public Builder useVirtualThreads() {
            this.config = ParallelConfig.withVirtualThreads();
            return this;
        }

        public Builder parallelism(int parallelism) {
            this.config = new ParallelConfig(parallelism, config.useVirtualThreads(), config.timeout());
            return this;
        }

        public Builder timeout(Duration timeout) {
            this.config = new ParallelConfig(config.parallelism(), config.useVirtualThreads(), timeout);
            return this;
        }

        public ParallelExporter build() {
            return new ParallelExporter(this);
        }
    }
}

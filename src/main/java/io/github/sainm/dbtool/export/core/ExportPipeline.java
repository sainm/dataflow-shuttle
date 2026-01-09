package io.github.sainm.dbtool.export.core;

import io.github.sainm.dbtool.datasource.DataSourceManager;
import io.github.sainm.dbtool.export.ExportFormat;
import io.github.sainm.dbtool.export.ExportOptions;
import io.github.sainm.dbtool.export.ExportResult;
import io.github.sainm.dbtool.format.FormatHandler;
import io.github.sainm.dbtool.format.CsvHandler;
import io.github.sainm.dbtool.format.JsonHandler;

import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.*;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;

/**
 * Export pipeline using Template Method pattern with functional composition.
 * Supports incremental and resumable exports with Java 21 features.
 */
public final class ExportPipeline {

    private final DataSourceManager dataSourceManager;
    private final StateRepository stateRepository;
    private final ExportConfig config;

    private ExportPipeline(Builder builder) {
        this.dataSourceManager = Objects.requireNonNull(builder.dataSourceManager);
        this.stateRepository = builder.stateRepository;
        this.config = builder.config;
    }

    public static Builder builder() {
        return new Builder();
    }

    // ==================== Export Operations ====================

    /**
     * Executes an incremental export based on timestamp.
     */
    public ExportResult executeIncremental(
            String tableName,
            String timestampColumn,
            LocalDateTime since,
            ExportOptions options) {

        String operationId = generateOperationId(tableName, "incremental");
        var queryParams = new ExportFunctions.IncrementalQueryParams(
            tableName, timestampColumn, since, options.whereClause());

        String sql = ExportFunctions.incrementalQueryBuilder().apply(queryParams);

        return executeExport(operationId, tableName, sql, options, 
            createRowProcessor(options));
    }

    /**
     * Executes a resumable export with checkpoint support.
     */
    public ExportResult executeResumable(
            String tableName,
            String primaryKey,
            ExportOptions options) {

        String operationId = generateOperationId(tableName, "resumable");
        return executeResumable(operationId, tableName, primaryKey, options);
    }

    /**
     * Resumes an export from a saved state.
     */
    public ExportResult resume(String operationId, String primaryKey, ExportOptions options) {
        if (stateRepository == null) {
            throw new IllegalStateException("StateRepository required for resume operations");
        }

        ExportState state = stateRepository.load(operationId)
            .orElseThrow(() -> new IllegalArgumentException("No state found for: " + operationId));

        if (!state.canResume()) {
            throw new IllegalStateException("Cannot resume state: " + state);
        }

        String lastKey = switch (state) {
            case ExportState.InProgress s -> s.lastProcessedKey();
            case ExportState.Paused s -> s.lastProcessedKey();
            default -> null;
        };

        var queryParams = new ExportFunctions.ResumableQueryParams(
            state.tableName(), primaryKey, lastKey, options.whereClause());

        String sql = ExportFunctions.resumableQueryBuilder().apply(queryParams);

        return executeExport(operationId, state.tableName(), sql, options,
            createRowProcessor(options), lastKey != null);
    }

    // ==================== Core Export Logic ====================

    private ExportResult executeResumable(
            String operationId,
            String tableName,
            String primaryKey,
            ExportOptions options) {

        // Check for existing state
        String lastKey = null;
        if (stateRepository != null) {
            var existingState = stateRepository.load(operationId);
            if (existingState.isPresent() && existingState.get().canResume()) {
                lastKey = switch (existingState.get()) {
                    case ExportState.InProgress s -> s.lastProcessedKey();
                    case ExportState.Paused s -> s.lastProcessedKey();
                    default -> null;
                };
            }
        }

        var queryParams = new ExportFunctions.ResumableQueryParams(
            tableName, primaryKey, lastKey, options.whereClause());

        String sql = ExportFunctions.resumableQueryBuilder().apply(queryParams);

        return executeExport(operationId, tableName, sql, options,
            createRowProcessorWithKeyExtractor(options, primaryKey), lastKey != null);
    }

    private ExportResult executeExport(
            String operationId,
            String tableName,
            String sql,
            ExportOptions options,
            RowProcessor processor) {
        return executeExport(operationId, tableName, sql, options, processor, false);
    }

    private ExportResult executeExport(
            String operationId,
            String tableName,
            String sql,
            ExportOptions options,
            RowProcessor processor,
            boolean append) {

        long startTime = System.currentTimeMillis();
        long rowCount = 0;
        String lastKey = null;
        MessageDigest digest = createDigest();

        try {
            Connection conn = dataSourceManager.getConnection();
            long totalRows = countRows(conn, tableName, options.whereClause());

            // Initialize state
            if (stateRepository != null) {
                var initialState = new ExportState.InProgress(
                    operationId, tableName, LocalDateTime.now(),
                    0, totalRows, null, options.outputPath(), Map.of()
                );
                stateRepository.save(initialState);
            }

            try (PreparedStatement stmt = conn.prepareStatement(sql);
                 ResultSet rs = stmt.executeQuery()) {

                ResultSetMetaData metaData = rs.getMetaData();
                Set<String> excludeSet = options.excludeColumns() != null 
                    ? new HashSet<>(options.excludeColumns()) : Set.of();
                List<String> columns = ExportFunctions.columnExtractor(excludeSet).apply(metaData);

                // Create output
                Files.createDirectories(options.outputPath().getParent());
                OpenOption[] openOptions = append
                    ? new OpenOption[]{StandardOpenOption.CREATE, StandardOpenOption.APPEND}
                    : new OpenOption[]{StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING};

                try (OutputStream out = new BufferedOutputStream(
                        Files.newOutputStream(options.outputPath(), openOptions))) {

                    FormatHandler<Map<String, Object>> handler = createHandler(options);
                    var batchProcessor = ExportFunctions.batchProcessor(
                        options.batchSize(),
                        (batch, output) -> handler.write(batch, output)
                    );

                    // Row extraction function
                    Function<ResultSet, Map<String, Object>> extractor = 
                        ExportFunctions.rowExtractor(columns);

                    // Process rows
                    while (rs.next()) {
                        Map<String, Object> row = extractor.apply(rs);
                        row = processor.process(row);

                        // Update checksum
                        ExportFunctions.checksumUpdater(digest).accept(row);

                        batchProcessor.add(row, out);
                        rowCount++;

                        // Extract key for resumable exports
                        lastKey = processor.extractKey(rs);

                        // Save checkpoint periodically
                        if (stateRepository != null && rowCount % config.checkpointInterval() == 0) {
                            saveProgress(operationId, tableName, rowCount, totalRows, 
                                lastKey, options.outputPath());
                        }
                    }

                    // Flush remaining
                    batchProcessor.flush(out);
                }
            }

            Duration duration = Duration.ofMillis(System.currentTimeMillis() - startTime);
            String checksum = ExportFunctions.bytesToHex().apply(digest.digest());

            // Mark completed
            if (stateRepository != null) {
                var completedState = new ExportState.Completed(
                    operationId, tableName, LocalDateTime.now(),
                    rowCount, options.outputPath(), checksum, duration
                );
                stateRepository.save(completedState);
            }

            return ExportResult.success(rowCount, options.outputPath(), checksum, duration);

        } catch (Exception e) {
            Duration duration = Duration.ofMillis(System.currentTimeMillis() - startTime);

            // Save failed state
            if (stateRepository != null) {
                try {
                    var failedState = new ExportState.Failed(
                        operationId, tableName, rowCount, 0, lastKey,
                        options.outputPath(), e.getMessage(), e
                    );
                    stateRepository.save(failedState);
                } catch (IOException ignored) {}
            }

            return ExportResult.failure(e.getMessage(), rowCount, options.outputPath(), duration);
        }
    }

    // ==================== Helper Methods ====================

    private RowProcessor createRowProcessor(ExportOptions options) {
        UnaryOperator<Map<String, Object>> transformer = ExportFunctions.compose(
            ExportFunctions.columnMapper(options.columnMapping()),
            ExportFunctions.dataMasker(options.maskColumns(), this::maskValue)
        );
        return new RowProcessor(transformer, rs -> null);
    }

    private RowProcessor createRowProcessorWithKeyExtractor(ExportOptions options, String primaryKey) {
        UnaryOperator<Map<String, Object>> transformer = ExportFunctions.compose(
            ExportFunctions.columnMapper(options.columnMapping()),
            ExportFunctions.dataMasker(options.maskColumns(), this::maskValue)
        );
        return new RowProcessor(transformer, rs -> {
            try {
                Object value = rs.getObject(primaryKey);
                return value != null ? value.toString() : null;
            } catch (SQLException e) {
                return null;
            }
        });
    }

    private Object maskValue(Object value) {
        if (value == null) return null;
        String str = value.toString();
        if (str.length() <= 4) return "****";
        return "****" + str.substring(str.length() - 4);
    }

    private long countRows(Connection conn, String tableName, String whereClause) throws SQLException {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM ").append(tableName);
        if (whereClause != null && !whereClause.isBlank()) {
            sql.append(" WHERE ").append(whereClause);
        }
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql.toString())) {
            return rs.next() ? rs.getLong(1) : 0;
        }
    }

    private void saveProgress(String operationId, String tableName, long processedRows,
                             long totalRows, String lastKey, Path outputPath) {
        try {
            var state = new ExportState.InProgress(
                operationId, tableName, LocalDateTime.now(),
                processedRows, totalRows, lastKey, outputPath, Map.of()
            );
            stateRepository.save(state);
        } catch (IOException ignored) {}
    }

    @SuppressWarnings("unchecked")
    private FormatHandler<Map<String, Object>> createHandler(ExportOptions options) {
        return switch (options.format()) {
            case CSV -> (FormatHandler<Map<String, Object>>) (FormatHandler<?>) 
                new CsvHandler(options.delimiter());
            case JSON -> (FormatHandler<Map<String, Object>>) (FormatHandler<?>) 
                new JsonHandler();
            case SQL -> throw new UnsupportedOperationException(
                "SQL format not supported for pipeline export");
        };
    }

    private MessageDigest createDigest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }

    private String generateOperationId(String tableName, String type) {
        return String.format("%s_%s_%d", type, tableName, System.currentTimeMillis());
    }

    // ==================== Inner Classes ====================

    /**
     * Row processor with transformation and key extraction.
     */
    private record RowProcessor(
        UnaryOperator<Map<String, Object>> transformer,
        Function<ResultSet, String> keyExtractor
    ) {
        Map<String, Object> process(Map<String, Object> row) {
            return transformer.apply(row);
        }

        String extractKey(ResultSet rs) {
            return keyExtractor.apply(rs);
        }
    }

    /**
     * Export configuration.
     */
    public record ExportConfig(
        int checkpointInterval,
        int defaultBatchSize,
        boolean useVirtualThreads
    ) {
        public static ExportConfig defaults() {
            return new ExportConfig(5000, 1000, true);
        }
    }

    // ==================== Builder ====================

    public static class Builder {
        private DataSourceManager dataSourceManager;
        private StateRepository stateRepository;
        private ExportConfig config = ExportConfig.defaults();

        public Builder dataSourceManager(DataSourceManager dataSourceManager) {
            this.dataSourceManager = dataSourceManager;
            return this;
        }

        public Builder stateRepository(StateRepository stateRepository) {
            this.stateRepository = stateRepository;
            return this;
        }

        public Builder config(ExportConfig config) {
            this.config = config;
            return this;
        }

        public Builder checkpointInterval(int interval) {
            this.config = new ExportConfig(interval, config.defaultBatchSize(), config.useVirtualThreads());
            return this;
        }

        public ExportPipeline build() {
            return new ExportPipeline(this);
        }
    }
}

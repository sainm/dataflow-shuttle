package io.github.sainm.dbtool.export.core;

import io.github.sainm.dbtool.datasource.DataSourceManager;
import io.github.sainm.dbtool.export.ExportFormat;
import io.github.sainm.dbtool.export.ExportOptions;
import io.github.sainm.dbtool.export.ExportResult;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.*;

/**
 * Facade for simplified export operations.
 * Provides a fluent API using Java 21 features and functional patterns.
 */
public final class ExportFacade implements AutoCloseable {

    private final DataSourceManager dataSourceManager;
    private final StateRepository stateRepository;
    private final MetadataStore metadataStore;
    private final ExportPipeline pipeline;
    private final ParallelExporter parallelExporter;

    private ExportFacade(Builder builder) {
        this.dataSourceManager = Objects.requireNonNull(builder.dataSourceManager);
        this.stateRepository = builder.stateRepository;
        this.metadataStore = builder.metadataStore;
        
        this.pipeline = ExportPipeline.builder()
            .dataSourceManager(dataSourceManager)
            .stateRepository(stateRepository)
            .checkpointInterval(builder.checkpointInterval)
            .build();

        this.parallelExporter = ParallelExporter.builder()
            .dataSourceManager(dataSourceManager)
            .stateRepository(stateRepository)
            .config(builder.parallelConfig)
            .build();
    }

    public static Builder builder() {
        return new Builder();
    }

    // ==================== Simple Export Operations ====================

    /**
     * Exports a table to CSV.
     */
    public ExportResult exportToCsv(String tableName, Path outputPath) {
        return export(tableName, ExportOptions.builder()
            .format(ExportFormat.CSV)
            .outputPath(outputPath)
            .build());
    }

    /**
     * Exports a table to JSON.
     */
    public ExportResult exportToJson(String tableName, Path outputPath) {
        return export(tableName, ExportOptions.builder()
            .format(ExportFormat.JSON)
            .outputPath(outputPath)
            .build());
    }

    /**
     * Exports a table with custom options.
     */
    public ExportResult export(String tableName, ExportOptions options) {
        return pipeline.executeIncremental(
            tableName, "id", LocalDateTime.of(1970, 1, 1, 0, 0), options);
    }

    // ==================== Incremental Export ====================

    /**
     * Performs an incremental export based on timestamp.
     */
    public ExportResult exportIncremental(
            String tableName,
            String timestampColumn,
            LocalDateTime since,
            ExportOptions options) {
        return pipeline.executeIncremental(tableName, timestampColumn, since, options);
    }

    /**
     * Performs an auto-incremental export using stored metadata.
     */
    public ExportResult exportIncrementalAuto(
            String tableName,
            String timestampColumn,
            ExportOptions options) {
        
        LocalDateTime since = Optional.ofNullable(metadataStore)
            .flatMap(store -> store.getLastExportTime(tableName))
            .orElse(LocalDateTime.of(1970, 1, 1, 0, 0));

        ExportResult result = pipeline.executeIncremental(
            tableName, timestampColumn, since, options);

        // Update metadata on success
        if (result.success() && metadataStore != null) {
            try {
                metadataStore.save(MetadataStore.ExportMeta.builder()
                    .tableName(tableName)
                    .timestampColumn(timestampColumn)
                    .lastExportTime(LocalDateTime.now())
                    .rowCount(result.rowCount())
                    .checksum(result.checksum())
                    .outputFile(result.outputPath().toString())
                    .build());
            } catch (Exception ignored) {}
        }

        return result;
    }

    // ==================== Resumable Export ====================

    /**
     * Performs a resumable export with checkpoint support.
     */
    public ExportResult exportResumable(
            String tableName,
            String primaryKey,
            ExportOptions options) {
        return pipeline.executeResumable(tableName, primaryKey, options);
    }

    /**
     * Resumes an interrupted export.
     */
    public ExportResult resume(String operationId, String primaryKey, ExportOptions options) {
        return pipeline.resume(operationId, primaryKey, options);
    }

    /**
     * Lists all resumable operations.
     */
    public List<String> listResumable() {
        if (stateRepository == null) {
            return Collections.emptyList();
        }
        try {
            return stateRepository.listResumable();
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    // ==================== Parallel Export ====================

    /**
     * Exports multiple tables in parallel.
     */
    public List<ExportResult> exportParallel(
            List<String> tableNames,
            Path outputDir,
            ExportFormat format) {
        
        return parallelExporter.exportTables(tableNames, tableName ->
            ExportOptions.builder()
                .format(format)
                .outputPath(outputDir.resolve(tableName + format.getExtension()))
                .build()
        );
    }

    /**
     * Exports multiple tables with custom options provider.
     */
    public List<ExportResult> exportParallel(
            List<String> tableNames,
            Function<String, ExportOptions> optionsProvider) {
        return parallelExporter.exportTables(tableNames, optionsProvider);
    }

    /**
     * Exports multiple tables and returns a summary.
     */
    public ParallelExporter.ExportSummary exportParallelWithSummary(
            List<String> tableNames,
            Function<String, ExportOptions> optionsProvider) {
        return parallelExporter.exportWithSummary(tableNames, optionsProvider);
    }

    // ==================== Fluent Export Builder ====================

    /**
     * Creates a fluent export builder for a table.
     */
    public TableExportBuilder forTable(String tableName) {
        return new TableExportBuilder(tableName);
    }

    /**
     * Fluent builder for table exports.
     */
    public class TableExportBuilder {
        private final String tableName;
        private ExportFormat format = ExportFormat.CSV;
        private Path outputPath;
        private String whereClause;
        private List<String> excludeColumns = Collections.emptyList();
        private Map<String, String> columnMapping = Collections.emptyMap();
        private List<String> maskColumns = Collections.emptyList();
        private boolean compress = false;
        private boolean encrypt = false;
        private String encryptionKey;
        private int batchSize = 1000;

        private TableExportBuilder(String tableName) {
            this.tableName = tableName;
        }

        public TableExportBuilder format(ExportFormat format) {
            this.format = format;
            return this;
        }

        public TableExportBuilder toCsv() {
            this.format = ExportFormat.CSV;
            return this;
        }

        public TableExportBuilder toJson() {
            this.format = ExportFormat.JSON;
            return this;
        }

        public TableExportBuilder outputPath(Path path) {
            this.outputPath = path;
            return this;
        }

        public TableExportBuilder where(String whereClause) {
            this.whereClause = whereClause;
            return this;
        }

        public TableExportBuilder exclude(String... columns) {
            this.excludeColumns = Arrays.asList(columns);
            return this;
        }

        public TableExportBuilder mapColumn(String from, String to) {
            if (this.columnMapping.isEmpty()) {
                this.columnMapping = new HashMap<>();
            }
            ((Map<String, String>) this.columnMapping).put(from, to);
            return this;
        }

        public TableExportBuilder mask(String... columns) {
            this.maskColumns = Arrays.asList(columns);
            return this;
        }

        public TableExportBuilder compress() {
            this.compress = true;
            return this;
        }

        public TableExportBuilder encrypt(String key) {
            this.encrypt = true;
            this.encryptionKey = key;
            return this;
        }

        public TableExportBuilder batchSize(int size) {
            this.batchSize = size;
            return this;
        }

        public ExportResult execute() {
            ExportOptions options = ExportOptions.builder()
                .format(format)
                .outputPath(outputPath)
                .whereClause(whereClause)
                .excludeColumns(excludeColumns)
                .columnMapping(columnMapping)
                .maskColumns(maskColumns)
                .compress(compress)
                .encrypt(encrypt)
                .encryptionKey(encryptionKey)
                .batchSize(batchSize)
                .build();

            return export(tableName, options);
        }

        public ExportResult executeIncremental(String timestampColumn, LocalDateTime since) {
            ExportOptions options = buildOptions();
            return exportIncremental(tableName, timestampColumn, since, options);
        }

        public ExportResult executeIncrementalAuto(String timestampColumn) {
            ExportOptions options = buildOptions();
            return exportIncrementalAuto(tableName, timestampColumn, options);
        }

        public ExportResult executeResumable(String primaryKey) {
            ExportOptions options = buildOptions();
            return exportResumable(tableName, primaryKey, options);
        }

        private ExportOptions buildOptions() {
            return ExportOptions.builder()
                .format(format)
                .outputPath(outputPath)
                .whereClause(whereClause)
                .excludeColumns(excludeColumns)
                .columnMapping(columnMapping)
                .maskColumns(maskColumns)
                .compress(compress)
                .encrypt(encrypt)
                .encryptionKey(encryptionKey)
                .batchSize(batchSize)
                .build();
        }
    }

    // ==================== State Management ====================

    /**
     * Gets the current state of an operation.
     */
    public Optional<ExportState> getState(String operationId) {
        if (stateRepository == null) {
            return Optional.empty();
        }
        return stateRepository.load(operationId);
    }

    /**
     * Pauses an in-progress operation.
     */
    public void pause(String operationId) throws Exception {
        if (stateRepository == null) {
            throw new IllegalStateException("StateRepository required for pause");
        }
        
        ExportState state = stateRepository.load(operationId)
            .orElseThrow(() -> new IllegalArgumentException("No state found: " + operationId));

        if (state instanceof ExportState.InProgress inProgress) {
            stateRepository.save(ExportState.Paused.from(inProgress));
        }
    }

    /**
     * Cleans up completed or failed operations.
     */
    public void cleanup(String operationId) throws Exception {
        if (stateRepository != null) {
            stateRepository.delete(operationId);
        }
    }

    // ==================== Metadata Operations ====================

    /**
     * Gets export metadata for a table.
     */
    public Optional<MetadataStore.ExportMeta> getMetadata(String tableName) {
        if (metadataStore == null) {
            return Optional.empty();
        }
        return metadataStore.load(tableName);
    }

    /**
     * Gets the last export time for a table.
     */
    public Optional<LocalDateTime> getLastExportTime(String tableName) {
        if (metadataStore == null) {
            return Optional.empty();
        }
        return metadataStore.getLastExportTime(tableName);
    }

    @Override
    public void close() {
        parallelExporter.shutdown();
    }

    // ==================== Builder ====================

    public static class Builder {
        private DataSourceManager dataSourceManager;
        private StateRepository stateRepository;
        private MetadataStore metadataStore;
        private int checkpointInterval = 5000;
        private ParallelExporter.ParallelConfig parallelConfig = 
            ParallelExporter.ParallelConfig.defaults();

        public Builder dataSourceManager(DataSourceManager dataSourceManager) {
            this.dataSourceManager = dataSourceManager;
            return this;
        }

        public Builder stateDir(Path stateDir) {
            this.stateRepository = new StateRepository(stateDir);
            return this;
        }

        public Builder stateRepository(StateRepository stateRepository) {
            this.stateRepository = stateRepository;
            return this;
        }

        public Builder metadataPath(Path metadataPath) {
            this.metadataStore = new MetadataStore(metadataPath);
            return this;
        }

        public Builder metadataStore(MetadataStore metadataStore) {
            this.metadataStore = metadataStore;
            return this;
        }

        public Builder checkpointInterval(int interval) {
            this.checkpointInterval = interval;
            return this;
        }

        public Builder parallelConfig(ParallelExporter.ParallelConfig config) {
            this.parallelConfig = config;
            return this;
        }

        public Builder useVirtualThreads() {
            this.parallelConfig = ParallelExporter.ParallelConfig.withVirtualThreads();
            return this;
        }

        public ExportFacade build() {
            return new ExportFacade(this);
        }
    }
}

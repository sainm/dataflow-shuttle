package io.github.sainm.dbtool.cli;

import io.github.sainm.dbtool.config.AppConfig;
import io.github.sainm.dbtool.config.ConnectionConfig;
import io.github.sainm.dbtool.datasource.DataSourceManager;
import io.github.sainm.dbtool.datasource.DataSourceManagerImpl;
import io.github.sainm.dbtool.datasource.DatabaseType;
import io.github.sainm.dbtool.export.*;
import io.github.sainm.dbtool.io.ProgressTracker;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.ParentCommand;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

/**
 * Export command for exporting data from database tables.
 * Requirements: 5.1 - Export command with argument parsing
 */
@Command(
    name = "export",
    description = "Export data from a database table or query to a file.",
    mixinStandardHelpOptions = true
)
public class ExportCommand implements Callable<Integer> {

    @ParentCommand
    private MainCommand parent;

    @Parameters(index = "0", description = "Table name to export (or use --query for custom SQL)")
    private String tableName;

    @Option(names = {"-o", "--output"}, required = true, description = "Output file path")
    private Path outputPath;

    @Option(names = {"-f", "--format"}, description = "Export format: CSV, JSON, SQL (default: auto-detect from extension)")
    private ExportFormat format;

    @Option(names = {"--query"}, description = "Custom SQL query to export (overrides table name)")
    private String query;

    @Option(names = {"--where"}, description = "WHERE clause for filtering data")
    private String whereClause;

    @Option(names = {"--exclude"}, description = "Columns to exclude (comma-separated)")
    private String excludeColumns;

    @Option(names = {"--mask"}, description = "Columns to mask (comma-separated)")
    private String maskColumns;

    @Option(names = {"--column-map"}, description = "Column mapping (format: old1=new1,old2=new2)")
    private String columnMapping;

    @Option(names = {"--delimiter"}, description = "CSV delimiter (default: ,)")
    private String delimiter = ",";

    @Option(names = {"--compress"}, description = "Compress output with GZIP")
    private boolean compress;

    @Option(names = {"--encrypt"}, description = "Encrypt output with AES")
    private boolean encrypt;

    @Option(names = {"--encryption-key"}, description = "Encryption key (required if --encrypt is used)")
    private String encryptionKey;

    @Option(names = {"--batch-size"}, description = "Batch size for processing (default: 1000)")
    private int batchSize = 1000;

    @Option(names = {"--incremental"}, description = "Enable incremental export")
    private boolean incremental;

    @Option(names = {"--timestamp-column"}, description = "Timestamp column for incremental export")
    private String timestampColumn;

    @Option(names = {"--since"}, description = "Export rows modified since this time (ISO format: yyyy-MM-ddTHH:mm:ss)")
    private String since;

    @Option(names = {"--schema-only"}, description = "Export only table schema (DDL)")
    private boolean schemaOnly;

    // Database connection options (can override config file)
    @Option(names = {"--url"}, description = "Database JDBC URL")
    private String dbUrl;

    @Option(names = {"--username"}, description = "Database username")
    private String dbUsername;

    @Option(names = {"--password"}, description = "Database password")
    private String dbPassword;

    @Option(names = {"--db-type"}, description = "Database type: MYSQL, POSTGRESQL, ORACLE, SQLSERVER, H2")
    private DatabaseType dbType;

    @Option(names = {"--database"}, description = "Database name from config file")
    private String databaseName = "source";

    @Override
    public Integer call() throws Exception {
        // Validate options
        if (encrypt && (encryptionKey == null || encryptionKey.isBlank())) {
            throw new IllegalArgumentException("Encryption key is required when --encrypt is used");
        }

        if (incremental && (timestampColumn == null || since == null)) {
            throw new IllegalArgumentException("--timestamp-column and --since are required for incremental export");
        }

        // Auto-detect format from file extension if not specified
        if (format == null) {
            format = ExportFormat.fromFilename(outputPath.toString());
        }

        // Build connection config
        ConnectionConfig connectionConfig = buildConnectionConfig();

        // Create data source manager
        try (DataSourceManagerImpl dataSourceManager = new DataSourceManagerImpl()) {
            dataSourceManager.createPooledDataSource(connectionConfig);

            // Create exporter
            Exporter exporter = new ExporterImpl(dataSourceManager);

            // Handle schema-only export
            if (schemaOnly) {
                return exportSchema(exporter);
            }

            // Build export options
            ExportOptions options = buildExportOptions();

            // Execute export
            ExportResult result;
            if (query != null && !query.isBlank()) {
                System.out.println("Exporting query results to: " + outputPath);
                result = exporter.exportQuery(query, options);
            } else if (incremental) {
                System.out.println("Exporting incremental data from table: " + tableName);
                LocalDateTime sinceTime = LocalDateTime.parse(since, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
                result = exporter.exportIncremental(tableName, timestampColumn, sinceTime, options);
            } else {
                System.out.println("Exporting table: " + tableName + " to: " + outputPath);
                result = exporter.exportTable(tableName, options);
            }

            // Print result
            printResult(result);

            return result.success() ? 0 : 1;
        }
    }

    private ConnectionConfig buildConnectionConfig() {
        // Check if CLI options are provided
        if (dbUrl != null && dbUsername != null && dbPassword != null) {
            return ConnectionConfig.builder()
                .url(dbUrl)
                .username(dbUsername)
                .password(dbPassword)
                .databaseType(dbType)
                .usePool(true)
                .build();
        }

        // Load from config file
        if (parent != null && parent.getConfigPath() != null) {
            AppConfig appConfig = parent.loadConfig();
            AppConfig.DatabaseConfig dbConfig = appConfig.databases().get(databaseName);
            
            if (dbConfig == null) {
                throw new IllegalArgumentException("Database '" + databaseName + "' not found in config file");
            }

            return ConnectionConfig.builder()
                .url(dbConfig.url())
                .username(dbConfig.username())
                .password(dbConfig.password())
                .databaseType(dbConfig.type())
                .usePool(dbConfig.pool() != null && dbConfig.pool().enabled())
                .build();
        }

        throw new IllegalArgumentException(
            "Database connection required. Use --url, --username, --password or provide a config file with -c");
    }

    private ExportOptions buildExportOptions() {
        ExportOptions.Builder builder = ExportOptions.builder()
            .format(format)
            .outputPath(outputPath)
            .delimiter(delimiter)
            .compress(compress)
            .encrypt(encrypt)
            .encryptionKey(encryptionKey)
            .whereClause(whereClause)
            .batchSize(batchSize);

        // Parse exclude columns
        if (excludeColumns != null && !excludeColumns.isBlank()) {
            builder.excludeColumns(Arrays.asList(excludeColumns.split(",")));
        }

        // Parse mask columns
        if (maskColumns != null && !maskColumns.isBlank()) {
            builder.maskColumns(Arrays.asList(maskColumns.split(",")));
        }

        // Parse column mapping
        if (columnMapping != null && !columnMapping.isBlank()) {
            Map<String, String> mapping = new HashMap<>();
            for (String pair : columnMapping.split(",")) {
                String[] parts = pair.split("=");
                if (parts.length == 2) {
                    mapping.put(parts[0].trim(), parts[1].trim());
                }
            }
            builder.columnMapping(mapping);
        }

        return builder.build();
    }

    private int exportSchema(Exporter exporter) throws Exception {
        System.out.println("Exporting schema for table: " + tableName);
        
        String ddl = exporter.exportSchema(tableName);
        
        java.nio.file.Files.writeString(outputPath, ddl);
        
        System.out.println("Schema exported successfully to: " + outputPath);
        return 0;
    }

    private void printResult(ExportResult result) {
        if (result.success()) {
            System.out.println("Export completed successfully!");
            System.out.println("  Rows exported: " + result.rowCount());
            System.out.println("  Output file: " + result.outputPath());
            System.out.println("  Duration: " + result.duration());
            if (result.checksum() != null) {
                System.out.println("  Checksum: " + result.checksum());
            }
        } else {
            System.err.println("Export failed: " + result.errorMessage());
            System.err.println("  Rows processed: " + result.rowCount());
            System.err.println("  Duration: " + result.duration());
        }
    }

    // Setters for testing
    public void setParent(MainCommand parent) {
        this.parent = parent;
    }

    public void setTableName(String tableName) {
        this.tableName = tableName;
    }

    public void setOutputPath(Path outputPath) {
        this.outputPath = outputPath;
    }

    public void setFormat(ExportFormat format) {
        this.format = format;
    }

    public void setDbUrl(String dbUrl) {
        this.dbUrl = dbUrl;
    }

    public void setDbUsername(String dbUsername) {
        this.dbUsername = dbUsername;
    }

    public void setDbPassword(String dbPassword) {
        this.dbPassword = dbPassword;
    }

    public void setDbType(DatabaseType dbType) {
        this.dbType = dbType;
    }
}

package io.github.sainm.dbtool.cli;

import io.github.sainm.dbtool.config.AppConfig;
import io.github.sainm.dbtool.config.ConnectionConfig;
import io.github.sainm.dbtool.datasource.DataSourceManagerImpl;
import io.github.sainm.dbtool.datasource.DatabaseType;
import io.github.sainm.dbtool.load.*;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.ParentCommand;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Callable;

/**
 * Import command for importing data into database tables.
 * Requirements: 5.2 - Import command with argument parsing
 */
@Command(
    name = "import",
    description = "Import data from a file into a database table.",
    mixinStandardHelpOptions = true
)
public class ImportCommand implements Callable<Integer> {

    @ParentCommand
    private MainCommand parent;

    @Parameters(index = "0", description = "Input file path to import")
    private Path inputPath;

    @Option(names = {"-t", "--table"}, required = true, description = "Target table name")
    private String tableName;

    @Option(names = {"-f", "--format"}, description = "Import format: CSV, JSON, SQL (default: auto-detect from extension)")
    private ImportFormat format;

    @Option(names = {"--create-table"}, description = "Create table if it doesn't exist")
    private boolean createTable;

    @Option(names = {"--truncate"}, description = "Truncate table before import")
    private boolean truncateFirst;

    @Option(names = {"--batch-size"}, description = "Batch size for processing (default: 500)")
    private int batchSize = 500;

    @Option(names = {"--no-transaction"}, description = "Disable transaction (not recommended)")
    private boolean noTransaction;

    @Option(names = {"--column-map"}, description = "Column mapping (format: source1=target1,source2=target2)")
    private String columnMapping;

    @Option(names = {"--type-override"}, description = "Type overrides (format: column1=VARCHAR,column2=INTEGER)")
    private String typeOverrides;

    @Option(names = {"--sql-file"}, description = "Execute SQL file directly (ignores other options)")
    private boolean sqlFile;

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
    private String databaseName = "target";

    @Override
    public Integer call() throws Exception {
        // Validate input file exists
        if (!java.nio.file.Files.exists(inputPath)) {
            throw new IllegalArgumentException("Input file not found: " + inputPath);
        }

        // Auto-detect format from file extension if not specified
        if (format == null && !sqlFile) {
            format = ImportFormat.fromFilename(inputPath.toString());
        }

        // Build connection config
        ConnectionConfig connectionConfig = buildConnectionConfig();

        // Create data source manager
        try (DataSourceManagerImpl dataSourceManager = new DataSourceManagerImpl()) {
            dataSourceManager.createPooledDataSource(connectionConfig);

            // Create importer
            Importer importer = new ImporterImpl(dataSourceManager);

            // Execute import
            ImportResult result;
            if (sqlFile || inputPath.toString().toLowerCase().endsWith(".sql")) {
                System.out.println("Executing SQL file: " + inputPath);
                result = importer.executeSqlFile(inputPath);
            } else {
                System.out.println("Importing data from: " + inputPath + " to table: " + tableName);
                ImportOptions options = buildImportOptions();
                result = importer.importFromFile(inputPath, tableName, options);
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

    private ImportOptions buildImportOptions() {
        ImportOptions.Builder builder = ImportOptions.builder()
            .format(format)
            .createTable(createTable)
            .truncateFirst(truncateFirst)
            .batchSize(batchSize)
            .useTransaction(!noTransaction);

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

        // Parse type overrides
        if (typeOverrides != null && !typeOverrides.isBlank()) {
            Map<String, String> overrides = new HashMap<>();
            for (String pair : typeOverrides.split(",")) {
                String[] parts = pair.split("=");
                if (parts.length == 2) {
                    overrides.put(parts[0].trim(), parts[1].trim());
                }
            }
            builder.typeOverrides(overrides);
        }

        return builder.build();
    }

    private void printResult(ImportResult result) {
        if (result.success()) {
            System.out.println("Import completed successfully!");
            System.out.println("  Rows inserted: " + result.rowsInserted());
            System.out.println("  Duration: " + result.duration());
        } else {
            System.err.println("Import completed with errors.");
            System.err.println("  Rows inserted: " + result.rowsInserted());
            System.err.println("  Rows failed: " + result.rowsFailed());
            System.err.println("  Duration: " + result.duration());
            
            if (!result.errors().isEmpty()) {
                System.err.println("  Errors:");
                for (String error : result.errors()) {
                    System.err.println("    - " + error);
                }
            }
        }
    }

    // Setters for testing
    public void setParent(MainCommand parent) {
        this.parent = parent;
    }

    public void setInputPath(Path inputPath) {
        this.inputPath = inputPath;
    }

    public void setTableName(String tableName) {
        this.tableName = tableName;
    }

    public void setFormat(ImportFormat format) {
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

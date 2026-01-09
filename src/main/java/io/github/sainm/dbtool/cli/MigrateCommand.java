package io.github.sainm.dbtool.cli;

import io.github.sainm.dbtool.config.AppConfig;
import io.github.sainm.dbtool.config.ConnectionConfig;
import io.github.sainm.dbtool.datasource.DatabaseType;
import io.github.sainm.dbtool.migrate.MigrationOptions;
import io.github.sainm.dbtool.migrate.MigrationResult;
import io.github.sainm.dbtool.migrate.Migrator;
import io.github.sainm.dbtool.migrate.MigratorImpl;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.ParentCommand;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;

/**
 * Migrate command for cross-database migration.
 * Requirements: 9.1 - Direct database-to-database transfer
 */
@Command(
    name = "migrate",
    description = "Migrate data directly between two databases.",
    mixinStandardHelpOptions = true
)
public class MigrateCommand implements Callable<Integer> {

    @ParentCommand
    private MainCommand parent;

    @Parameters(description = "Table names to migrate (comma-separated or multiple arguments)")
    private List<String> tableNames;

    @Option(names = {"--schema"}, description = "Migrate entire schema")
    private String schemaName;

    @Option(names = {"--include-schema"}, description = "Include table schema (DDL) in migration", defaultValue = "true")
    private boolean includeSchema;

    @Option(names = {"--include-data"}, description = "Include table data in migration", defaultValue = "true")
    private boolean includeData;

    @Option(names = {"--include-indexes"}, description = "Include indexes in migration", defaultValue = "true")
    private boolean includeIndexes;

    @Option(names = {"--parallelism"}, description = "Number of parallel threads for migration (default: 4)")
    private int parallelism = 4;

    @Option(names = {"--batch-size"}, description = "Batch size for data transfer (default: 1000)")
    private int batchSize = 1000;

    // Source database options
    @Option(names = {"--source-url"}, description = "Source database JDBC URL")
    private String sourceUrl;

    @Option(names = {"--source-username"}, description = "Source database username")
    private String sourceUsername;

    @Option(names = {"--source-password"}, description = "Source database password")
    private String sourcePassword;

    @Option(names = {"--source-type"}, description = "Source database type: MYSQL, POSTGRESQL, ORACLE, SQLSERVER, H2")
    private DatabaseType sourceType;

    @Option(names = {"--source"}, description = "Source database name from config file")
    private String sourceName = "source";

    // Target database options
    @Option(names = {"--target-url"}, description = "Target database JDBC URL")
    private String targetUrl;

    @Option(names = {"--target-username"}, description = "Target database username")
    private String targetUsername;

    @Option(names = {"--target-password"}, description = "Target database password")
    private String targetPassword;

    @Option(names = {"--target-type"}, description = "Target database type: MYSQL, POSTGRESQL, ORACLE, SQLSERVER, H2")
    private DatabaseType targetType;

    @Option(names = {"--target"}, description = "Target database name from config file")
    private String targetName = "target";

    @Override
    public Integer call() throws Exception {
        // Validate input
        if ((tableNames == null || tableNames.isEmpty()) && schemaName == null) {
            throw new IllegalArgumentException("Either table names or --schema must be specified");
        }

        // Build connection configs
        ConnectionConfig sourceConfig = buildSourceConfig();
        ConnectionConfig targetConfig = buildTargetConfig();

        // Build migration options
        MigrationOptions options = MigrationOptions.builder()
            .sourceConfig(sourceConfig)
            .targetConfig(targetConfig)
            .includeSchema(includeSchema)
            .includeData(includeData)
            .includeIndexes(includeIndexes)
            .parallelism(parallelism)
            .batchSize(batchSize)
            .build();

        // Create migrator
        Migrator migrator = new MigratorImpl();

        // Execute migration
        if (schemaName != null) {
            System.out.println("Migrating schema: " + schemaName);
            MigrationResult result = migrator.migrateSchema(schemaName, options);
            printResult(result);
            return result.success() ? 0 : 1;
        } else {
            // Handle comma-separated table names
            List<String> tables = expandTableNames(tableNames);
            
            if (tables.size() == 1) {
                System.out.println("Migrating table: " + tables.get(0));
                MigrationResult result = migrator.migrateTable(tables.get(0), options);
                printResult(result);
                return result.success() ? 0 : 1;
            } else {
                System.out.println("Migrating " + tables.size() + " tables in parallel...");
                List<MigrationResult> results = migrator.migrateTables(tables, options);
                printResults(results);
                
                boolean allSuccess = results.stream().allMatch(MigrationResult::success);
                return allSuccess ? 0 : 1;
            }
        }
    }

    private List<String> expandTableNames(List<String> names) {
        return names.stream()
            .flatMap(name -> Arrays.stream(name.split(",")))
            .map(String::trim)
            .filter(name -> !name.isEmpty())
            .toList();
    }

    private ConnectionConfig buildSourceConfig() {
        // Check if CLI options are provided
        if (sourceUrl != null && sourceUsername != null && sourcePassword != null) {
            return ConnectionConfig.builder()
                .url(sourceUrl)
                .username(sourceUsername)
                .password(sourcePassword)
                .databaseType(sourceType)
                .usePool(true)
                .build();
        }

        // Load from config file
        if (parent != null && parent.getConfigPath() != null) {
            AppConfig appConfig = parent.loadConfig();
            AppConfig.DatabaseConfig dbConfig = appConfig.databases().get(sourceName);
            
            if (dbConfig == null) {
                throw new IllegalArgumentException("Source database '" + sourceName + "' not found in config file");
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
            "Source database connection required. Use --source-url, --source-username, --source-password " +
            "or provide a config file with -c");
    }

    private ConnectionConfig buildTargetConfig() {
        // Check if CLI options are provided
        if (targetUrl != null && targetUsername != null && targetPassword != null) {
            return ConnectionConfig.builder()
                .url(targetUrl)
                .username(targetUsername)
                .password(targetPassword)
                .databaseType(targetType)
                .usePool(true)
                .build();
        }

        // Load from config file
        if (parent != null && parent.getConfigPath() != null) {
            AppConfig appConfig = parent.loadConfig();
            AppConfig.DatabaseConfig dbConfig = appConfig.databases().get(targetName);
            
            if (dbConfig == null) {
                throw new IllegalArgumentException("Target database '" + targetName + "' not found in config file");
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
            "Target database connection required. Use --target-url, --target-username, --target-password " +
            "or provide a config file with -c");
    }

    private void printResult(MigrationResult result) {
        if (result.success()) {
            System.out.println("Migration completed successfully!");
            System.out.println("  Table: " + result.tableName());
            System.out.println("  Rows migrated: " + result.rowsMigrated());
            System.out.println("  Duration: " + result.duration());
        } else {
            System.err.println("Migration failed for table: " + result.tableName());
            System.err.println("  Error: " + result.errorMessage());
            System.err.println("  Duration: " + result.duration());
        }
    }

    private void printResults(List<MigrationResult> results) {
        long totalRows = 0;
        int successCount = 0;
        int failCount = 0;

        System.out.println("\nMigration Results:");
        System.out.println("==================");

        for (MigrationResult result : results) {
            if (result.success()) {
                successCount++;
                totalRows += result.rowsMigrated();
                System.out.println("  [OK] " + result.tableName() + ": " + 
                    result.rowsMigrated() + " rows (" + result.duration() + ")");
            } else {
                failCount++;
                System.err.println("  [X] " + result.tableName() + ": " + result.errorMessage());
            }
        }

        System.out.println("\nSummary:");
        System.out.println("  Tables succeeded: " + successCount);
        System.out.println("  Tables failed: " + failCount);
        System.out.println("  Total rows migrated: " + totalRows);
    }

    // Setters for testing
    public void setParent(MainCommand parent) {
        this.parent = parent;
    }

    public void setTableNames(List<String> tableNames) {
        this.tableNames = tableNames;
    }

    public void setSchemaName(String schemaName) {
        this.schemaName = schemaName;
    }

    public void setSourceUrl(String sourceUrl) {
        this.sourceUrl = sourceUrl;
    }

    public void setSourceUsername(String sourceUsername) {
        this.sourceUsername = sourceUsername;
    }

    public void setSourcePassword(String sourcePassword) {
        this.sourcePassword = sourcePassword;
    }

    public void setSourceType(DatabaseType sourceType) {
        this.sourceType = sourceType;
    }

    public void setTargetUrl(String targetUrl) {
        this.targetUrl = targetUrl;
    }

    public void setTargetUsername(String targetUsername) {
        this.targetUsername = targetUsername;
    }

    public void setTargetPassword(String targetPassword) {
        this.targetPassword = targetPassword;
    }

    public void setTargetType(DatabaseType targetType) {
        this.targetType = targetType;
    }
}

package io.github.sainm.dbtool.migrate;

import io.github.sainm.dbtool.config.ConnectionConfig;
import io.github.sainm.dbtool.config.PoolConfig;
import io.github.sainm.dbtool.datasource.DataSourceManagerImpl;
import io.github.sainm.dbtool.datasource.DatabaseType;
import io.github.sainm.dbtool.transform.TypeConverter;
import io.github.sainm.dbtool.transform.TypeConverterImpl;
import net.jqwik.api.*;
import org.assertj.core.api.Assertions;

import java.sql.*;
import java.util.*;

/**
 * Property-based tests for migration operations.
 */
class MigratorPropertyTest {

    private final TypeConverter typeConverter = new TypeConverterImpl();

    /**
     * Property 8: Cross-Database Migration Preserves Data
     * For any source database table, after migration to a target database,
     * querying the target table should return equivalent data with the same row count.
     * 
     * **Feature: db-import-export-tool, Property 8: Cross-Database Migration Preserves Data**
     * **Validates: Requirements 9.1, 9.4**
     */
    @Property(tries = 50)
    void crossDatabaseMigrationPreservesData(@ForAll("recordCounts") int recordCount) throws Exception {
        String sourceUrl = "jdbc:h2:mem:source_" + System.nanoTime() + ";DB_CLOSE_DELAY=-1";
        String targetUrl = "jdbc:h2:mem:target_" + System.nanoTime() + ";DB_CLOSE_DELAY=-1";

        ConnectionConfig sourceConfig = ConnectionConfig.builder()
            .url(sourceUrl)
            .username("sa")
            .password("")
            .databaseType(DatabaseType.H2)
            .usePool(true)
            .poolConfig(new PoolConfig(1, 5, 30000, 600000, 1800000))
            .build();

        ConnectionConfig targetConfig = ConnectionConfig.builder()
            .url(targetUrl)
            .username("sa")
            .password("")
            .databaseType(DatabaseType.H2)
            .usePool(true)
            .poolConfig(new PoolConfig(1, 5, 30000, 600000, 1800000))
            .build();

        try (DataSourceManagerImpl sourceDs = new DataSourceManagerImpl();
             DataSourceManagerImpl targetDs = new DataSourceManagerImpl()) {

            sourceDs.createPooledDataSource(sourceConfig);
            targetDs.createPooledDataSource(targetConfig);

            String tableName = "TEST_MIGRATE";
            
            // Create and populate source table
            try (Connection conn = sourceDs.getConnection();
                 Statement stmt = conn.createStatement()) {
                stmt.execute("CREATE TABLE " + tableName + " (ID INT PRIMARY KEY, NAME VARCHAR(100), AMOUNT INT)");
                
                for (int i = 0; i < recordCount; i++) {
                    stmt.execute("INSERT INTO " + tableName + " VALUES (" + i + ", 'name" + i + "', " + (i * 10) + ")");
                }
            }

            // Create target table manually (same structure)
            try (Connection conn = targetDs.getConnection();
                 Statement stmt = conn.createStatement()) {
                stmt.execute("CREATE TABLE " + tableName + " (ID INT PRIMARY KEY, NAME VARCHAR(100), AMOUNT INT)");
            }

            // Migrate data only (skip schema)
            Migrator migrator = new MigratorImpl();
            MigrationOptions options = MigrationOptions.builder()
                .sourceConfig(sourceConfig)
                .targetConfig(targetConfig)
                .includeSchema(false)  // Skip schema migration
                .includeData(true)
                .batchSize(100)
                .build();

            MigrationResult result = migrator.migrateTable(tableName, options);

            // Verify migration success
            Assertions.assertThat(result.success())
                .as("Migration should succeed")
                .isTrue();
            Assertions.assertThat(result.rowsMigrated())
                .as("All rows should be migrated")
                .isEqualTo(recordCount);

            // Verify data in target
            try (Connection conn = targetDs.getConnection();
                 Statement stmt = conn.createStatement();
                 ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM " + tableName)) {
                rs.next();
                int targetCount = rs.getInt(1);
                Assertions.assertThat(targetCount)
                    .as("Target should have same row count")
                    .isEqualTo(recordCount);
            }
        }
    }

    /**
     * Property 9: Type Conversion Between Databases
     * For any supported data type in the source database, the type converter 
     * should produce a valid equivalent type in the target database.
     * 
     * **Feature: db-import-export-tool, Property 9: Type Conversion Between Databases**
     * **Validates: Requirements 9.2**
     */
    @Property(tries = 100)
    void typeConversionBetweenDatabases(
            @ForAll("sourceTypes") String sourceType,
            @ForAll("databaseTypePairs") DatabaseTypePair dbPair) {
        
        String convertedType = typeConverter.convertType(
            sourceType, dbPair.source(), dbPair.target()
        );

        // Verify conversion produces non-empty result
        Assertions.assertThat(convertedType)
            .as("Converted type should not be empty")
            .isNotBlank();

        // Verify conversion is consistent (same input -> same output)
        String convertedAgain = typeConverter.convertType(
            sourceType, dbPair.source(), dbPair.target()
        );
        Assertions.assertThat(convertedAgain)
            .as("Type conversion should be deterministic")
            .isEqualTo(convertedType);

        // Verify same database returns same type
        if (dbPair.source() == dbPair.target()) {
            // For same database, type should be preserved (possibly with size formatting)
            Assertions.assertThat(convertedType.toUpperCase())
                .as("Same database should preserve type")
                .containsIgnoringCase(sourceType.replaceAll("\\(.*\\)", "").trim());
        }
    }

    /**
     * Property: Type conversion is supported for common types
     * 
     * **Feature: db-import-export-tool, Property 9: Type Conversion Between Databases**
     * **Validates: Requirements 9.2**
     */
    @Property(tries = 100)
    void commonTypesAreSupported(
            @ForAll("commonTypes") String commonType,
            @ForAll("databaseTypes") DatabaseType target) {
        
        // Common types should be supported for all database targets
        boolean supported = typeConverter.isConversionSupported(
            commonType, DatabaseType.H2, target
        );

        Assertions.assertThat(supported)
            .as("Common type %s should be supported for %s", commonType, target)
            .isTrue();
    }

    // Providers

    @Provide
    Arbitrary<Integer> recordCounts() {
        return Arbitraries.integers().between(1, 100);
    }

    @Provide
    Arbitrary<String> sourceTypes() {
        return Arbitraries.of(
            "INT", "INTEGER", "BIGINT", "SMALLINT",
            "VARCHAR", "CHAR", "TEXT",
            "DECIMAL", "NUMERIC", "FLOAT", "DOUBLE",
            "BOOLEAN", "DATE", "TIME", "TIMESTAMP"
        );
    }

    @Provide
    Arbitrary<String> commonTypes() {
        return Arbitraries.of(
            "INT", "VARCHAR", "TEXT", "BOOLEAN", "DATE", "TIMESTAMP"
        );
    }

    @Provide
    Arbitrary<DatabaseTypePair> databaseTypePairs() {
        return Arbitraries.of(DatabaseType.values())
            .flatMap(source -> Arbitraries.of(DatabaseType.values())
                .map(target -> new DatabaseTypePair(source, target)));
    }

    @Provide
    Arbitrary<DatabaseType> databaseTypes() {
        return Arbitraries.of(DatabaseType.values());
    }

    record DatabaseTypePair(DatabaseType source, DatabaseType target) {}
}

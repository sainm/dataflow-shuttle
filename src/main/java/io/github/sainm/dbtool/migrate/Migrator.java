package io.github.sainm.dbtool.migrate;

import java.util.List;

/**
 * Interface for cross-database migration operations.
 * Requirements: 9.1, 9.3, 9.4 - Direct database-to-database transfer
 */
public interface Migrator {

    /**
     * Migrate a single table from source to target database.
     * Requirements: 9.1 - Transfer data directly between databases
     *
     * @param tableName the table to migrate
     * @param options migration options
     * @return migration result
     */
    MigrationResult migrateTable(String tableName, MigrationOptions options);

    /**
     * Migrate multiple tables in parallel.
     * Requirements: 9.4 - Support parallel transfer for multiple tables
     *
     * @param tableNames list of tables to migrate
     * @param options migration options
     * @return list of migration results
     */
    List<MigrationResult> migrateTables(List<String> tableNames, MigrationOptions options);

    /**
     * Migrate an entire schema.
     *
     * @param schemaName the schema to migrate
     * @param options migration options
     * @return migration result
     */
    MigrationResult migrateSchema(String schemaName, MigrationOptions options);
}

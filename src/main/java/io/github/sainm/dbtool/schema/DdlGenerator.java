package io.github.sainm.dbtool.schema;

import io.github.sainm.dbtool.datasource.DatabaseType;

/**
 * Interface for generating DDL statements.
 * Requirements: 7.1, 7.2, 7.4 - DDL generation with database-specific syntax
 */
public interface DdlGenerator {

    /**
     * Generate CREATE TABLE statement.
     *
     * @param tableInfo the table information
     * @return CREATE TABLE DDL
     */
    String generateCreateTable(TableInfo tableInfo);

    /**
     * Generate CREATE INDEX statements.
     *
     * @param tableInfo the table information
     * @return CREATE INDEX DDL statements
     */
    String generateCreateIndexes(TableInfo tableInfo);

    /**
     * Generate ALTER TABLE statements for constraints.
     *
     * @param tableInfo the table information
     * @return ALTER TABLE DDL statements
     */
    String generateConstraints(TableInfo tableInfo);

    /**
     * Generate DROP TABLE statement.
     *
     * @param tableName the table name
     * @param cascade whether to cascade
     * @return DROP TABLE DDL
     */
    String generateDropTable(String tableName, boolean cascade);

    /**
     * Generate complete DDL for a table (CREATE TABLE + indexes + constraints).
     *
     * @param tableInfo the table information
     * @return complete DDL
     */
    String generateCompleteDdl(TableInfo tableInfo);

    /**
     * Get the database type this generator is for.
     *
     * @return database type
     */
    DatabaseType getDatabaseType();
}

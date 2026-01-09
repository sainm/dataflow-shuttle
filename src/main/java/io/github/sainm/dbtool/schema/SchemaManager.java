package io.github.sainm.dbtool.schema;

import java.util.List;

/**
 * Interface for managing database schema operations.
 * Requirements: 7.1, 7.2 - Export table DDL and schema
 */
public interface SchemaManager {

    /**
     * Get table information including columns, indexes, and constraints.
     *
     * @param tableName the table name
     * @return table information
     */
    TableInfo getTableInfo(String tableName);

    /**
     * Get list of all tables in the current database/schema.
     *
     * @return list of table names
     */
    List<String> listTables();

    /**
     * Get list of all tables in a specific schema.
     *
     * @param schema the schema name
     * @return list of table names
     */
    List<String> listTables(String schema);

    /**
     * Check if a table exists.
     *
     * @param tableName the table name
     * @return true if table exists
     */
    boolean tableExists(String tableName);

    /**
     * Create a table from table info.
     *
     * @param tableInfo the table information
     */
    void createTable(TableInfo tableInfo);

    /**
     * Drop a table.
     *
     * @param tableName the table name
     * @param cascade whether to cascade drop dependent objects
     */
    void dropTable(String tableName, boolean cascade);
}

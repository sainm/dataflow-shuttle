package io.github.sainm.dbtool.export;

import java.time.LocalDateTime;

/**
 * Interface for exporting data from database tables.
 * Requirements: 2.1 - Export all data from a table
 * Requirements: 2.2 - Export custom SQL query results
 * Requirements: 2.6 - Use batch processing for large datasets
 */
public interface Exporter {

    /**
     * Export all data from a table.
     * Requirements: 2.1 - Export all data from specified table
     *
     * @param tableName the table to export
     * @param options export options
     * @return export result with row count and metadata
     * @throws ExportException if export fails
     */
    ExportResult exportTable(String tableName, ExportOptions options);

    /**
     * Export results of a custom SQL query.
     * Requirements: 2.2 - Export custom query results
     *
     * @param sql the SQL query to execute
     * @param options export options
     * @return export result with row count and metadata
     * @throws ExportException if export fails
     */
    ExportResult exportQuery(String sql, ExportOptions options);

    /**
     * Export table DDL (CREATE TABLE statement).
     * Requirements: 7.1 - Export table DDL
     *
     * @param tableName the table to export schema for
     * @return DDL statement as string
     * @throws ExportException if export fails
     */
    String exportSchema(String tableName);

    /**
     * Export data incrementally based on timestamp column.
     * Requirements: 10.2 - Incremental export based on timestamp
     *
     * @param tableName the table to export
     * @param timestampColumn column containing timestamps
     * @param since export rows modified after this time
     * @param options export options
     * @return export result with row count and metadata
     * @throws ExportException if export fails
     */
    ExportResult exportIncremental(String tableName, String timestampColumn,
                                   LocalDateTime since, ExportOptions options);
}

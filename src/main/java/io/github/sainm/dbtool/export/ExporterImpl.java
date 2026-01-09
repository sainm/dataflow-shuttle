package io.github.sainm.dbtool.export;

import io.github.sainm.dbtool.datasource.DataSourceManager;
import io.github.sainm.dbtool.format.CsvHandler;
import io.github.sainm.dbtool.format.FormatHandler;
import io.github.sainm.dbtool.format.JsonHandler;
import io.github.sainm.dbtool.format.SqlHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.*;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Implementation of Exporter interface.
 * Requirements: 2.1, 2.2, 2.6 - Export table/query with batch processing
 */
public class ExporterImpl implements Exporter {

    private static final Logger logger = LoggerFactory.getLogger(ExporterImpl.class);

    private final DataSourceManager dataSourceManager;

    public ExporterImpl(DataSourceManager dataSourceManager) {
        this.dataSourceManager = Objects.requireNonNull(dataSourceManager, "DataSourceManager cannot be null");
    }

    @Override
    public ExportResult exportTable(String tableName, ExportOptions options) {
        Objects.requireNonNull(tableName, "Table name cannot be null");
        Objects.requireNonNull(options, "Export options cannot be null");

        logger.info("Starting export of table: {}", tableName);

        String sql = buildSelectQuery(tableName, options);
        return executeExport(sql, tableName, options);
    }

    @Override
    public ExportResult exportQuery(String sql, ExportOptions options) {
        Objects.requireNonNull(sql, "SQL query cannot be null");
        Objects.requireNonNull(options, "Export options cannot be null");

        logger.info("Starting export of query: {}", sql.substring(0, Math.min(100, sql.length())));

        return executeExport(sql, null, options);
    }

    @Override
    public String exportSchema(String tableName) {
        Objects.requireNonNull(tableName, "Table name cannot be null");

        logger.info("Exporting schema for table: {}", tableName);

        try (Connection conn = dataSourceManager.getConnection()) {
            DatabaseMetaData metaData = conn.getMetaData();
            
            // Get table info
            StringBuilder ddl = new StringBuilder();
            ddl.append("CREATE TABLE ").append(tableName).append(" (\n");

            // Get columns
            List<String> columnDefs = new ArrayList<>();
            try (ResultSet columns = metaData.getColumns(null, null, tableName, null)) {
                while (columns.next()) {
                    String columnName = columns.getString("COLUMN_NAME");
                    String typeName = columns.getString("TYPE_NAME");
                    int columnSize = columns.getInt("COLUMN_SIZE");
                    int decimalDigits = columns.getInt("DECIMAL_DIGITS");
                    String nullable = columns.getString("IS_NULLABLE");
                    String defaultValue = columns.getString("COLUMN_DEF");

                    StringBuilder colDef = new StringBuilder();
                    colDef.append("  ").append(columnName).append(" ").append(typeName);

                    // Add size for certain types
                    if (needsSize(typeName)) {
                        colDef.append("(").append(columnSize);
                        if (decimalDigits > 0) {
                            colDef.append(",").append(decimalDigits);
                        }
                        colDef.append(")");
                    }

                    if ("NO".equals(nullable)) {
                        colDef.append(" NOT NULL");
                    }

                    if (defaultValue != null) {
                        colDef.append(" DEFAULT ").append(defaultValue);
                    }

                    columnDefs.add(colDef.toString());
                }
            }

            // Get primary key
            List<String> pkColumns = new ArrayList<>();
            try (ResultSet pk = metaData.getPrimaryKeys(null, null, tableName)) {
                while (pk.next()) {
                    pkColumns.add(pk.getString("COLUMN_NAME"));
                }
            }

            if (!pkColumns.isEmpty()) {
                columnDefs.add("  PRIMARY KEY (" + String.join(", ", pkColumns) + ")");
            }

            ddl.append(String.join(",\n", columnDefs));
            ddl.append("\n);");

            return ddl.toString();

        } catch (SQLException e) {
            throw new ExportException("Failed to export schema for table: " + tableName, tableName, 0, e);
        }
    }

    @Override
    public ExportResult exportIncremental(String tableName, String timestampColumn,
                                          LocalDateTime since, ExportOptions options) {
        Objects.requireNonNull(tableName, "Table name cannot be null");
        Objects.requireNonNull(timestampColumn, "Timestamp column cannot be null");
        Objects.requireNonNull(since, "Since timestamp cannot be null");
        Objects.requireNonNull(options, "Export options cannot be null");

        logger.info("Starting incremental export of table: {} since {}", tableName, since);

        String whereClause = options.whereClause();
        String incrementalWhere = timestampColumn + " > '" + since + "'";
        
        if (whereClause != null && !whereClause.isBlank()) {
            whereClause = "(" + whereClause + ") AND " + incrementalWhere;
        } else {
            whereClause = incrementalWhere;
        }

        ExportOptions incrementalOptions = ExportOptions.builder()
            .format(options.format())
            .outputPath(options.outputPath())
            .delimiter(options.delimiter())
            .compress(options.compress())
            .encrypt(options.encrypt())
            .encryptionKey(options.encryptionKey())
            .whereClause(whereClause)
            .excludeColumns(options.excludeColumns())
            .columnMapping(options.columnMapping())
            .maskColumns(options.maskColumns())
            .batchSize(options.batchSize())
            .build();

        return exportTable(tableName, incrementalOptions);
    }

    private String buildSelectQuery(String tableName, ExportOptions options) {
        StringBuilder sql = new StringBuilder("SELECT ");

        // Handle column exclusions
        List<String> excludeColumns = options.excludeColumns();
        if (excludeColumns.isEmpty()) {
            sql.append("*");
        } else {
            // Need to get actual columns and exclude
            sql.append("*"); // Will filter in result processing
        }

        sql.append(" FROM ").append(tableName);

        // Add WHERE clause
        if (options.whereClause() != null && !options.whereClause().isBlank()) {
            sql.append(" WHERE ").append(options.whereClause());
        }

        return sql.toString();
    }

    private ExportResult executeExport(String sql, String tableName, ExportOptions options) {
        Instant startTime = Instant.now();
        long rowCount = 0;
        Path outputPath = options.outputPath();
        MessageDigest digest;

        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new ExportException("SHA-256 algorithm not available", e);
        }

        try (Connection conn = dataSourceManager.getConnection();
             Statement stmt = conn.createStatement()) {

            // Use streaming for large result sets
            stmt.setFetchSize(options.batchSize());

            try (ResultSet rs = stmt.executeQuery(sql)) {
                ResultSetMetaData metaData = rs.getMetaData();
                List<String> columns = getColumns(metaData, options.excludeColumns());

                // Create format handler
                FormatHandler<Map<String, Object>> handler = createFormatHandler(options, tableName);

                // Create output stream
                if (outputPath == null) {
                    throw new ExportException("Output path is required");
                }

                Files.createDirectories(outputPath.getParent());

                try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(outputPath))) {
                    // Create iterator over result set
                    ResultSetIterator recordIterator = new ResultSetIterator(
                        rs, columns, options.columnMapping(), options.excludeColumns(), digest
                    );

                    // Write using streaming
                    handler.writeStreaming(recordIterator, out);

                    // Get final count
                    rowCount = recordIterator.getRowCount();
                }
            }

            Duration duration = Duration.between(startTime, Instant.now());
            String checksum = bytesToHex(digest.digest());

            logger.info("Export completed: {} rows in {}", rowCount, duration);

            return ExportResult.success(rowCount, outputPath, checksum, duration);

        } catch (SQLException e) {
            Duration duration = Duration.between(startTime, Instant.now());
            String errorMsg = String.format("SQL error during export: %s (SQLState: %s, ErrorCode: %d)",
                e.getMessage(), e.getSQLState(), e.getErrorCode());
            logger.error(errorMsg, e);
            
            if (tableName != null) {
                throw new ExportException(errorMsg, tableName, rowCount, e);
            }
            throw new ExportException(errorMsg, e);

        } catch (IOException e) {
            Duration duration = Duration.between(startTime, Instant.now());
            String errorMsg = "IO error during export: " + e.getMessage();
            logger.error(errorMsg, e);
            return ExportResult.failure(errorMsg, rowCount, outputPath, duration);
        }
    }

    private List<String> getColumns(ResultSetMetaData metaData, List<String> excludeColumns) throws SQLException {
        List<String> columns = new ArrayList<>();
        int columnCount = metaData.getColumnCount();
        
        for (int i = 1; i <= columnCount; i++) {
            String columnName = metaData.getColumnLabel(i);
            if (!excludeColumns.contains(columnName)) {
                columns.add(columnName);
            }
        }
        
        return columns;
    }

    private FormatHandler<Map<String, Object>> createFormatHandler(ExportOptions options, String tableName) {
        return switch (options.format()) {
            case CSV -> CsvHandler.builder()
                .delimiter(options.delimiter())
                .build();
            case JSON -> JsonHandler.builder()
                .prettyPrint(true)
                .build();
            case SQL -> SqlHandler.builder()
                .tableName(tableName != null ? tableName : "exported_data")
                .batchSize(options.batchSize())
                .build();
        };
    }

    private boolean needsSize(String typeName) {
        String upper = typeName.toUpperCase();
        return upper.contains("CHAR") || upper.contains("VARCHAR") || 
               upper.contains("DECIMAL") || upper.contains("NUMERIC");
    }

    private String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    /**
     * Iterator over ResultSet rows.
     */
    private static class ResultSetIterator implements Iterator<Map<String, Object>> {
        private final ResultSet rs;
        private final List<String> columns;
        private final Map<String, String> columnMapping;
        private final List<String> excludeColumns;
        private final MessageDigest digest;
        private boolean hasNext;
        private long rowCount = 0;

        ResultSetIterator(ResultSet rs, List<String> columns, 
                         Map<String, String> columnMapping, List<String> excludeColumns,
                         MessageDigest digest) {
            this.rs = rs;
            this.columns = columns;
            this.columnMapping = columnMapping;
            this.excludeColumns = excludeColumns;
            this.digest = digest;
            advance();
        }

        private void advance() {
            try {
                hasNext = rs.next();
            } catch (SQLException e) {
                throw new ExportException("Error reading result set", e);
            }
        }

        @Override
        public boolean hasNext() {
            return hasNext;
        }

        @Override
        public Map<String, Object> next() {
            if (!hasNext) {
                throw new NoSuchElementException();
            }

            try {
                Map<String, Object> record = new LinkedHashMap<>();
                
                for (String column : columns) {
                    if (!excludeColumns.contains(column)) {
                        Object value = rs.getObject(column);
                        String mappedName = columnMapping.getOrDefault(column, column);
                        record.put(mappedName, value);
                    }
                }

                rowCount++;
                // Update digest for checksum
                if (digest != null) {
                    digest.update(record.toString().getBytes());
                }
                advance();
                return record;

            } catch (SQLException e) {
                throw new ExportException("Error reading row", e);
            }
        }

        public long getRowCount() {
            return rowCount;
        }
    }
}

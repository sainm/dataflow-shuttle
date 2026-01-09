package io.github.sainm.dbtool.export;

import io.github.sainm.dbtool.datasource.DataSourceManager;
import io.github.sainm.dbtool.format.FormatHandler;
import io.github.sainm.dbtool.format.CsvHandler;
import io.github.sainm.dbtool.format.JsonHandler;
import io.github.sainm.dbtool.format.SqlHandler;

import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Handles incremental exports based on timestamp columns.
 * Requirements: 10.2 - Incremental export based on timestamp
 * Requirements: 10.3 - Generate and store export metadata
 */
public class IncrementalExporter {
    
    private final DataSourceManager dataSourceManager;
    private final int batchSize;
    private final Path metadataPath;
    
    private static final DateTimeFormatter TIMESTAMP_FORMAT = 
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String DEFAULT_METADATA_FILE = ".export-metadata";
    
    public IncrementalExporter(DataSourceManager dataSourceManager) {
        this(dataSourceManager, 1000, null);
    }
    
    public IncrementalExporter(DataSourceManager dataSourceManager, int batchSize) {
        this(dataSourceManager, batchSize, null);
    }
    
    public IncrementalExporter(DataSourceManager dataSourceManager, int batchSize, Path metadataPath) {
        this.dataSourceManager = dataSourceManager;
        this.batchSize = batchSize;
        this.metadataPath = metadataPath;
    }
    
    /**
     * Exports rows from a table where the timestamp column is greater than the given cutoff.
     * Requirements: 10.2 - Incremental export based on timestamp
     *
     * @param tableName       the table to export
     * @param timestampColumn the column containing timestamps
     * @param since           only export rows with timestamp > since
     * @param options         export options
     * @return export result
     */
    public ExportResult exportIncremental(String tableName, String timestampColumn,
                                          LocalDateTime since, ExportOptions options) {
        long startTime = System.currentTimeMillis();
        long rowCount = 0;
        MessageDigest digest;
        
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new ExportException("SHA-256 algorithm not available", e);
        }
        
        try {
            Connection conn = dataSourceManager.getConnection();
            
            // Build query with timestamp filter
            String sql = buildIncrementalQuery(tableName, timestampColumn, since, options);
            
            try (PreparedStatement stmt = conn.prepareStatement(sql);
                 ResultSet rs = stmt.executeQuery()) {
                
                ResultSetMetaData metaData = rs.getMetaData();
                List<String> columns = getColumnNames(metaData, options);
                
                // Create output file
                Path outputPath = options.outputPath();
                Files.createDirectories(outputPath.getParent());
                
                try (OutputStream out = new BufferedOutputStream(
                        Files.newOutputStream(outputPath))) {
                    
                    FormatHandler<Map<String, Object>> handler = createHandler(options);
                    List<Map<String, Object>> batch = new ArrayList<>();
                    
                    while (rs.next()) {
                        Map<String, Object> row = extractRow(rs, columns);
                        batch.add(row);
                        rowCount++;
                        
                        // Update checksum
                        digest.update(row.toString().getBytes());
                        
                        if (batch.size() >= batchSize) {
                            handler.write(batch, out);
                            batch.clear();
                        }
                    }
                    
                    // Write remaining rows
                    if (!batch.isEmpty()) {
                        handler.write(batch, out);
                    }
                }
            }
            
            long duration = System.currentTimeMillis() - startTime;
            String checksum = bytesToHex(digest.digest());
            LocalDateTime exportTime = LocalDateTime.now();
            
            // Save export metadata for next incremental export
            // Requirements: 10.3 - Generate and store export metadata
            saveExportMetadata(tableName, timestampColumn, exportTime, rowCount, checksum, options);
            
            return new ExportResult(
                true,
                rowCount,
                options.outputPath(),
                checksum,
                exportTime,
                java.time.Duration.ofMillis(duration),
                null
            );
            
        } catch (SQLException | IOException e) {
            long duration = System.currentTimeMillis() - startTime;
            return new ExportResult(
                false,
                rowCount,
                options.outputPath(),
                null,
                LocalDateTime.now(),
                java.time.Duration.ofMillis(duration),
                e.getMessage()
            );
        }
    }
    
    /**
     * Performs an incremental export using the last export timestamp from metadata.
     * Requirements: 10.2 - Incremental export based on last export time
     *
     * @param tableName       the table to export
     * @param timestampColumn the column containing timestamps
     * @param options         export options
     * @return export result
     */
    public ExportResult exportIncrementalAuto(String tableName, String timestampColumn,
                                              ExportOptions options) {
        Path metaPath = getMetadataPath(options);
        LocalDateTime since = getLastExportTimestamp(tableName, metaPath);
        
        if (since == null) {
            // First export - use epoch start
            since = LocalDateTime.of(1970, 1, 1, 0, 0, 0);
        }
        
        return exportIncremental(tableName, timestampColumn, since, options);
    }
    
    /**
     * Gets the last export timestamp for incremental exports.
     *
     * @param tableName the table name
     * @param metadataPath path to metadata file
     * @return the last export timestamp, or null if not found
     */
    public LocalDateTime getLastExportTimestamp(String tableName, Path metadataPath) {
        try {
            ExportMetadata metadata = ExportMetadata.load(metadataPath, tableName);
            return metadata != null ? metadata.lastExportTime() : null;
        } catch (IOException e) {
            return null;
        }
    }
    
    /**
     * Gets the export metadata for a table.
     *
     * @param tableName    the table name
     * @param metadataPath path to metadata file
     * @return the export metadata, or null if not found
     */
    public ExportMetadata getExportMetadata(String tableName, Path metadataPath) {
        try {
            return ExportMetadata.load(metadataPath, tableName);
        } catch (IOException e) {
            return null;
        }
    }
    
    private String buildIncrementalQuery(String tableName, String timestampColumn,
                                         LocalDateTime since, ExportOptions options) {
        StringBuilder sql = new StringBuilder("SELECT ");
        
        // Handle column selection
        if (options.excludeColumns() != null && !options.excludeColumns().isEmpty()) {
            sql.append("*"); // Will filter columns in extraction
        } else {
            sql.append("*");
        }
        
        sql.append(" FROM ").append(tableName);
        sql.append(" WHERE ").append(timestampColumn).append(" > '");
        sql.append(since.format(TIMESTAMP_FORMAT)).append("'");
        
        // Add additional WHERE clause if specified
        if (options.whereClause() != null && !options.whereClause().isEmpty()) {
            sql.append(" AND (").append(options.whereClause()).append(")");
        }
        
        sql.append(" ORDER BY ").append(timestampColumn);
        
        return sql.toString();
    }
    
    private List<String> getColumnNames(ResultSetMetaData metaData, ExportOptions options) 
            throws SQLException {
        List<String> columns = new ArrayList<>();
        Set<String> excludeSet = options.excludeColumns() != null 
            ? new HashSet<>(options.excludeColumns()) : Collections.emptySet();
        
        for (int i = 1; i <= metaData.getColumnCount(); i++) {
            String columnName = metaData.getColumnName(i);
            if (!excludeSet.contains(columnName.toLowerCase())) {
                columns.add(columnName);
            }
        }
        
        return columns;
    }
    
    private Map<String, Object> extractRow(ResultSet rs, List<String> columns) 
            throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        for (String column : columns) {
            row.put(column, rs.getObject(column));
        }
        return row;
    }
    
    @SuppressWarnings("unchecked")
    private FormatHandler<Map<String, Object>> createHandler(ExportOptions options) {
        return switch (options.format()) {
            case CSV -> (FormatHandler<Map<String, Object>>) (FormatHandler<?>) 
                new CsvHandler(options.delimiter() != null ? options.delimiter() : ",");
            case JSON -> (FormatHandler<Map<String, Object>>) (FormatHandler<?>) 
                new JsonHandler();
            case SQL -> throw new UnsupportedOperationException(
                "SQL format not supported for incremental export");
        };
    }
    
    /**
     * Saves export metadata for incremental exports.
     * Requirements: 10.3 - Generate and store export metadata (row count, checksum, timestamp)
     */
    private void saveExportMetadata(String tableName, String timestampColumn,
                                    LocalDateTime exportTime, long rowCount, 
                                    String checksum, ExportOptions options) 
            throws IOException {
        Path metaPath = getMetadataPath(options);
        
        ExportMetadata metadata = ExportMetadata.builder()
            .tableName(tableName)
            .timestampColumn(timestampColumn)
            .lastExportTime(exportTime)
            .rowCount(rowCount)
            .checksum(checksum)
            .outputFile(options.outputPath() != null ? options.outputPath().toString() : null)
            .build();
        
        metadata.save(metaPath);
    }
    
    private Path getMetadataPath(ExportOptions options) {
        if (metadataPath != null) {
            return metadataPath;
        }
        if (options.outputPath() != null) {
            return options.outputPath().getParent().resolve(DEFAULT_METADATA_FILE);
        }
        return Path.of(DEFAULT_METADATA_FILE);
    }
    
    private String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}

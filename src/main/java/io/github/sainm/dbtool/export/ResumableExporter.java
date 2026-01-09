package io.github.sainm.dbtool.export;

import io.github.sainm.dbtool.datasource.DataSourceManager;
import io.github.sainm.dbtool.format.FormatHandler;
import io.github.sainm.dbtool.format.CsvHandler;
import io.github.sainm.dbtool.format.JsonHandler;
import io.github.sainm.dbtool.export.CheckpointManager.Checkpoint;
import io.github.sainm.dbtool.export.CheckpointManager.CheckpointStatus;
import io.github.sainm.dbtool.export.ProgressState.OperationStatus;

import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Exporter with checkpoint and resume support.
 * Requirements: 10.1 - Save progress and allow resumption
 */
public class ResumableExporter {
    
    private final DataSourceManager dataSourceManager;
    private final CheckpointManager checkpointManager;
    private final Path progressDir;
    private final int batchSize;
    private final int checkpointInterval;
    
    public ResumableExporter(DataSourceManager dataSourceManager, Path checkpointDir) {
        this(dataSourceManager, checkpointDir, 1000, 5000);
    }
    
    public ResumableExporter(DataSourceManager dataSourceManager, Path checkpointDir,
                            int batchSize, int checkpointInterval) {
        this.dataSourceManager = dataSourceManager;
        this.checkpointManager = new CheckpointManager(checkpointDir);
        this.progressDir = checkpointDir;
        this.batchSize = batchSize;
        this.checkpointInterval = checkpointInterval;
    }
    
    /**
     * Exports a table with checkpoint support.
     *
     * @param tableName   the table to export
     * @param primaryKey  the primary key column for resume support
     * @param options     export options
     * @return export result
     */
    public ExportResult exportWithCheckpoint(String tableName, String primaryKey,
                                             ExportOptions options) {
        String operationId = CheckpointManager.generateOperationId(tableName, "export");
        return exportWithCheckpoint(operationId, tableName, primaryKey, options);
    }
    
    /**
     * Resumes an export from a checkpoint.
     *
     * @param operationId the operation ID to resume
     * @param primaryKey  the primary key column
     * @param options     export options
     * @return export result
     */
    public ExportResult resumeExport(String operationId, String primaryKey,
                                     ExportOptions options) throws IOException {
        Checkpoint checkpoint = checkpointManager.loadCheckpoint(operationId);
        if (checkpoint == null) {
            throw new ExportException("No checkpoint found for operation: " + operationId);
        }
        
        if (!checkpoint.canResume()) {
            throw new ExportException("Cannot resume operation with status: " + checkpoint.status());
        }
        
        return exportWithCheckpoint(operationId, checkpoint.tableName(), primaryKey, options);
    }
    
    private ExportResult exportWithCheckpoint(String operationId, String tableName,
                                              String primaryKey, ExportOptions options) {
        long startTime = System.currentTimeMillis();
        long rowCount = 0;
        String lastProcessedId = null;
        MessageDigest digest;
        
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new ExportException("SHA-256 algorithm not available", e);
        }
        
        try {
            // Check for existing checkpoint
            Checkpoint existingCheckpoint = checkpointManager.loadCheckpoint(operationId);
            if (existingCheckpoint != null && existingCheckpoint.canResume()) {
                rowCount = existingCheckpoint.processedRows();
                lastProcessedId = existingCheckpoint.lastProcessedId();
            }
            
            // Also check progress state
            ProgressState existingProgress = ProgressState.load(progressDir, operationId);
            if (existingProgress != null && existingProgress.canResume()) {
                rowCount = Math.max(rowCount, existingProgress.processedRows());
                if (existingProgress.lastProcessedKey() != null) {
                    lastProcessedId = existingProgress.lastProcessedKey();
                }
            }
            
            Connection conn = dataSourceManager.getConnection();
            
            // Get total row count
            long totalRows = getTotalRowCount(conn, tableName, options);
            
            // Initialize progress state
            // Requirements: 10.1 - Save progress
            ProgressState progressState = ProgressState.start(
                operationId, tableName, "export", totalRows, primaryKey, options.outputPath());
            if (rowCount > 0) {
                progressState = progressState.withProgress(rowCount, lastProcessedId);
            }
            progressState.save(progressDir);
            
            // Build query
            String sql = buildQuery(tableName, primaryKey, lastProcessedId, options);
            
            try (PreparedStatement stmt = conn.prepareStatement(sql);
                 ResultSet rs = stmt.executeQuery()) {
                
                ResultSetMetaData metaData = rs.getMetaData();
                List<String> columns = getColumnNames(metaData, options);
                
                // Create or append to output file
                Path outputPath = options.outputPath();
                Files.createDirectories(outputPath.getParent());
                
                boolean append = lastProcessedId != null;
                OpenOption[] openOptions = append 
                    ? new OpenOption[]{StandardOpenOption.CREATE, StandardOpenOption.APPEND}
                    : new OpenOption[]{StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING};
                
                try (OutputStream out = new BufferedOutputStream(
                        Files.newOutputStream(outputPath, openOptions))) {
                    
                    FormatHandler<Map<String, Object>> handler = createHandler(options);
                    List<Map<String, Object>> batch = new ArrayList<>();
                    long rowsSinceCheckpoint = 0;
                    
                    while (rs.next()) {
                        Map<String, Object> row = extractRow(rs, columns);
                        batch.add(row);
                        rowCount++;
                        rowsSinceCheckpoint++;
                        
                        // Update checksum
                        digest.update(row.toString().getBytes());
                        
                        // Update last processed ID
                        Object pkValue = rs.getObject(primaryKey);
                        lastProcessedId = pkValue != null ? pkValue.toString() : null;
                        
                        if (batch.size() >= batchSize) {
                            handler.write(batch, out);
                            batch.clear();
                        }
                        
                        // Save checkpoint periodically
                        // Requirements: 10.1 - Save progress for resumption
                        if (rowsSinceCheckpoint >= checkpointInterval) {
                            saveCheckpoint(operationId, tableName, rowCount, totalRows,
                                lastProcessedId, outputPath, CheckpointStatus.IN_PROGRESS);
                            progressState = progressState.withProgress(rowCount, lastProcessedId);
                            progressState.save(progressDir);
                            rowsSinceCheckpoint = 0;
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
            
            // Mark checkpoint as completed
            saveCheckpoint(operationId, tableName, rowCount, rowCount,
                lastProcessedId, options.outputPath(), CheckpointStatus.COMPLETED);
            progressState = progressState.withProgress(rowCount, lastProcessedId).complete();
            progressState.save(progressDir);
            
            return new ExportResult(
                true,
                rowCount,
                options.outputPath(),
                checksum,
                LocalDateTime.now(),
                java.time.Duration.ofMillis(duration),
                null
            );
            
        } catch (SQLException | IOException e) {
            // Save failed checkpoint
            try {
                saveCheckpoint(operationId, tableName, rowCount, 0,
                    lastProcessedId, options.outputPath(), CheckpointStatus.FAILED);
                ProgressState failedState = ProgressState.start(
                    operationId, tableName, "export", 0, primaryKey, options.outputPath())
                    .withProgress(rowCount, lastProcessedId)
                    .fail(e.getMessage());
                failedState.save(progressDir);
            } catch (IOException ignored) {
            }
            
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
     * Pauses an export operation.
     *
     * @param operationId the operation ID to pause
     */
    public void pauseExport(String operationId) throws IOException {
        Checkpoint checkpoint = checkpointManager.loadCheckpoint(operationId);
        if (checkpoint != null && checkpoint.status() == CheckpointStatus.IN_PROGRESS) {
            saveCheckpoint(operationId, checkpoint.tableName(), checkpoint.processedRows(),
                checkpoint.totalRows(), checkpoint.lastProcessedId(), checkpoint.outputPath(),
                CheckpointStatus.PAUSED);
        }
        
        // Also update progress state if exists
        if (ProgressState.exists(progressDir, operationId)) {
            ProgressState state = ProgressState.load(progressDir, operationId);
            if (state != null && state.status() == OperationStatus.IN_PROGRESS) {
                state.pause().save(progressDir);
            }
        }
    }
    
    /**
     * Gets the progress state for an operation.
     * Requirements: 10.1 - Track progress for resumption
     *
     * @param operationId the operation ID
     * @return progress state, or null if not found
     */
    public ProgressState getProgressState(String operationId) throws IOException {
        return ProgressState.load(progressDir, operationId);
    }
    
    /**
     * Lists all operations that can be resumed.
     * Requirements: 10.1 - Allow resumption of interrupted exports
     *
     * @return list of resumable operation IDs
     */
    public List<String> listResumableOperations() throws IOException {
        List<String> resumable = new ArrayList<>();
        
        // Check checkpoints
        for (String opId : checkpointManager.listCheckpoints()) {
            Checkpoint checkpoint = checkpointManager.loadCheckpoint(opId);
            if (checkpoint != null && checkpoint.canResume()) {
                resumable.add(opId);
            }
        }
        
        // Check progress states
        if (Files.exists(progressDir)) {
            try (var stream = Files.list(progressDir)) {
                stream.filter(p -> p.toString().endsWith(".progress"))
                    .forEach(p -> {
                        String filename = p.getFileName().toString();
                        String opId = filename.substring(0, filename.length() - ".progress".length());
                        try {
                            ProgressState state = ProgressState.load(progressDir, opId);
                            if (state != null && state.canResume() && !resumable.contains(opId)) {
                                resumable.add(opId);
                            }
                        } catch (IOException ignored) {
                        }
                    });
            }
        }
        
        return resumable;
    }
    
    /**
     * Cleans up completed or failed operations.
     *
     * @param operationId the operation ID to clean up
     */
    public void cleanupOperation(String operationId) throws IOException {
        checkpointManager.deleteCheckpoint(operationId);
        ProgressState.delete(progressDir, operationId);
    }
    
    /**
     * Gets the checkpoint manager.
     *
     * @return checkpoint manager
     */
    public CheckpointManager getCheckpointManager() {
        return checkpointManager;
    }
    
    /**
     * Gets the progress directory.
     *
     * @return progress directory path
     */
    public Path getProgressDir() {
        return progressDir;
    }
    
    private long getTotalRowCount(Connection conn, String tableName, ExportOptions options) 
            throws SQLException {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM ").append(tableName);
        if (options.whereClause() != null && !options.whereClause().isEmpty()) {
            sql.append(" WHERE ").append(options.whereClause());
        }
        
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql.toString())) {
            return rs.next() ? rs.getLong(1) : 0;
        }
    }
    
    private String buildQuery(String tableName, String primaryKey, String lastProcessedId,
                             ExportOptions options) {
        StringBuilder sql = new StringBuilder("SELECT * FROM ").append(tableName);
        
        List<String> conditions = new ArrayList<>();
        
        if (lastProcessedId != null) {
            conditions.add(primaryKey + " > '" + lastProcessedId + "'");
        }
        
        if (options.whereClause() != null && !options.whereClause().isEmpty()) {
            conditions.add("(" + options.whereClause() + ")");
        }
        
        if (!conditions.isEmpty()) {
            sql.append(" WHERE ").append(String.join(" AND ", conditions));
        }
        
        sql.append(" ORDER BY ").append(primaryKey);
        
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
                "SQL format not supported for resumable export");
        };
    }
    
    private void saveCheckpoint(String operationId, String tableName, long processedRows,
                               long totalRows, String lastProcessedId, Path outputPath,
                               CheckpointStatus status) throws IOException {
        Checkpoint checkpoint = new Checkpoint(
            operationId,
            tableName,
            processedRows,
            totalRows,
            lastProcessedId,
            outputPath,
            LocalDateTime.now(),
            status,
            null
        );
        checkpointManager.saveCheckpoint(operationId, checkpoint);
    }
    
    private String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}

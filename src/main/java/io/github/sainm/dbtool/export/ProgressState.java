package io.github.sainm.dbtool.export;

import java.io.*;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Properties;

/**
 * Tracks progress state for resumable export/import operations.
 * Requirements: 10.1 - Save progress and allow resumption
 */
public record ProgressState(
    String operationId,
    String tableName,
    String operationType,
    long processedRows,
    long totalRows,
    String lastProcessedKey,
    String primaryKeyColumn,
    Path outputPath,
    LocalDateTime startTime,
    LocalDateTime lastUpdateTime,
    OperationStatus status,
    String errorMessage
) {
    private static final DateTimeFormatter TIMESTAMP_FORMAT = 
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    
    /**
     * Operation status enum.
     */
    public enum OperationStatus {
        NOT_STARTED,
        IN_PROGRESS,
        PAUSED,
        COMPLETED,
        FAILED
    }
    
    /**
     * Calculates the progress percentage.
     *
     * @return progress percentage (0-100)
     */
    public double getProgressPercent() {
        if (totalRows <= 0) {
            return 0.0;
        }
        return Math.min(100.0, (processedRows * 100.0) / totalRows);
    }
    
    /**
     * Checks if the operation can be resumed.
     *
     * @return true if operation can be resumed
     */
    public boolean canResume() {
        return status == OperationStatus.IN_PROGRESS || status == OperationStatus.PAUSED;
    }
    
    /**
     * Checks if the operation is complete.
     *
     * @return true if operation is complete
     */
    public boolean isComplete() {
        return status == OperationStatus.COMPLETED;
    }
    
    /**
     * Checks if the operation has failed.
     *
     * @return true if operation has failed
     */
    public boolean hasFailed() {
        return status == OperationStatus.FAILED;
    }
    
    /**
     * Saves progress state to a file.
     *
     * @param progressDir directory to save progress files
     * @throws IOException if saving fails
     */
    public void save(Path progressDir) throws IOException {
        Files.createDirectories(progressDir);
        Path progressFile = progressDir.resolve(operationId + ".progress");
        
        Properties props = new Properties();
        props.setProperty("operationId", operationId);
        props.setProperty("tableName", tableName);
        props.setProperty("operationType", operationType);
        props.setProperty("processedRows", String.valueOf(processedRows));
        props.setProperty("totalRows", String.valueOf(totalRows));
        props.setProperty("lastProcessedKey", lastProcessedKey != null ? lastProcessedKey : "");
        props.setProperty("primaryKeyColumn", primaryKeyColumn != null ? primaryKeyColumn : "");
        props.setProperty("outputPath", outputPath != null ? outputPath.toString() : "");
        props.setProperty("startTime", startTime != null ? startTime.format(TIMESTAMP_FORMAT) : "");
        props.setProperty("lastUpdateTime", lastUpdateTime.format(TIMESTAMP_FORMAT));
        props.setProperty("status", status.name());
        props.setProperty("errorMessage", errorMessage != null ? errorMessage : "");
        
        try (OutputStream out = Files.newOutputStream(progressFile)) {
            props.store(out, "Progress state for operation: " + operationId);
        }
    }
    
    /**
     * Loads progress state from a file.
     *
     * @param progressDir directory containing progress files
     * @param operationId the operation ID to load
     * @return the progress state, or null if not found
     * @throws IOException if loading fails
     */
    public static ProgressState load(Path progressDir, String operationId) throws IOException {
        Path progressFile = progressDir.resolve(operationId + ".progress");
        
        if (!Files.exists(progressFile)) {
            return null;
        }
        
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(progressFile)) {
            props.load(in);
        }
        
        String lastProcessedKey = props.getProperty("lastProcessedKey");
        String primaryKeyColumn = props.getProperty("primaryKeyColumn");
        String outputPathStr = props.getProperty("outputPath");
        String startTimeStr = props.getProperty("startTime");
        String errorMessage = props.getProperty("errorMessage");
        
        return new ProgressState(
            props.getProperty("operationId"),
            props.getProperty("tableName"),
            props.getProperty("operationType"),
            Long.parseLong(props.getProperty("processedRows", "0")),
            Long.parseLong(props.getProperty("totalRows", "0")),
            lastProcessedKey != null && !lastProcessedKey.isEmpty() ? lastProcessedKey : null,
            primaryKeyColumn != null && !primaryKeyColumn.isEmpty() ? primaryKeyColumn : null,
            outputPathStr != null && !outputPathStr.isEmpty() ? Path.of(outputPathStr) : null,
            startTimeStr != null && !startTimeStr.isEmpty() ? LocalDateTime.parse(startTimeStr, TIMESTAMP_FORMAT) : null,
            LocalDateTime.parse(props.getProperty("lastUpdateTime"), TIMESTAMP_FORMAT),
            OperationStatus.valueOf(props.getProperty("status")),
            errorMessage != null && !errorMessage.isEmpty() ? errorMessage : null
        );
    }
    
    /**
     * Checks if progress state exists for an operation.
     *
     * @param progressDir directory containing progress files
     * @param operationId the operation ID to check
     * @return true if progress state exists
     */
    public static boolean exists(Path progressDir, String operationId) {
        return Files.exists(progressDir.resolve(operationId + ".progress"));
    }
    
    /**
     * Deletes progress state for an operation.
     *
     * @param progressDir directory containing progress files
     * @param operationId the operation ID to delete
     * @throws IOException if deletion fails
     */
    public static void delete(Path progressDir, String operationId) throws IOException {
        Files.deleteIfExists(progressDir.resolve(operationId + ".progress"));
    }
    
    /**
     * Creates a new progress state for starting an operation.
     *
     * @param operationId     unique operation identifier
     * @param tableName       the table being processed
     * @param operationType   type of operation (export/import)
     * @param totalRows       total rows to process
     * @param primaryKeyColumn primary key column for resume
     * @param outputPath      output file path
     * @return new progress state
     */
    public static ProgressState start(String operationId, String tableName, String operationType,
                                      long totalRows, String primaryKeyColumn, Path outputPath) {
        LocalDateTime now = LocalDateTime.now();
        return new ProgressState(
            operationId,
            tableName,
            operationType,
            0,
            totalRows,
            null,
            primaryKeyColumn,
            outputPath,
            now,
            now,
            OperationStatus.IN_PROGRESS,
            null
        );
    }
    
    /**
     * Creates an updated progress state with new processed count.
     *
     * @param processedRows    new processed row count
     * @param lastProcessedKey last processed primary key value
     * @return updated progress state
     */
    public ProgressState withProgress(long processedRows, String lastProcessedKey) {
        return new ProgressState(
            operationId,
            tableName,
            operationType,
            processedRows,
            totalRows,
            lastProcessedKey,
            primaryKeyColumn,
            outputPath,
            startTime,
            LocalDateTime.now(),
            OperationStatus.IN_PROGRESS,
            null
        );
    }
    
    /**
     * Creates a completed progress state.
     *
     * @return completed progress state
     */
    public ProgressState complete() {
        return new ProgressState(
            operationId,
            tableName,
            operationType,
            processedRows,
            totalRows,
            lastProcessedKey,
            primaryKeyColumn,
            outputPath,
            startTime,
            LocalDateTime.now(),
            OperationStatus.COMPLETED,
            null
        );
    }
    
    /**
     * Creates a paused progress state.
     *
     * @return paused progress state
     */
    public ProgressState pause() {
        return new ProgressState(
            operationId,
            tableName,
            operationType,
            processedRows,
            totalRows,
            lastProcessedKey,
            primaryKeyColumn,
            outputPath,
            startTime,
            LocalDateTime.now(),
            OperationStatus.PAUSED,
            null
        );
    }
    
    /**
     * Creates a failed progress state.
     *
     * @param errorMessage the error message
     * @return failed progress state
     */
    public ProgressState fail(String errorMessage) {
        return new ProgressState(
            operationId,
            tableName,
            operationType,
            processedRows,
            totalRows,
            lastProcessedKey,
            primaryKeyColumn,
            outputPath,
            startTime,
            LocalDateTime.now(),
            OperationStatus.FAILED,
            errorMessage
        );
    }
    
    /**
     * Generates a unique operation ID.
     *
     * @param tableName     the table name
     * @param operationType the operation type
     * @return unique operation ID
     */
    public static String generateOperationId(String tableName, String operationType) {
        return String.format("%s_%s_%d", operationType, tableName, System.currentTimeMillis());
    }
}

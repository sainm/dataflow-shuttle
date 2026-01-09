package io.github.sainm.dbtool.export;

import java.io.*;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Properties;

/**
 * Manages checkpoints for resumable export/import operations.
 */
public class CheckpointManager {
    
    private static final String CHECKPOINT_EXTENSION = ".checkpoint";
    private static final DateTimeFormatter TIMESTAMP_FORMAT = 
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    
    private final Path checkpointDir;
    
    public CheckpointManager(Path checkpointDir) {
        this.checkpointDir = checkpointDir;
    }
    
    /**
     * Saves a checkpoint for an operation.
     *
     * @param operationId unique identifier for the operation
     * @param checkpoint  the checkpoint data
     * @throws IOException if saving fails
     */
    public void saveCheckpoint(String operationId, Checkpoint checkpoint) throws IOException {
        Files.createDirectories(checkpointDir);
        Path checkpointFile = getCheckpointPath(operationId);
        
        Properties props = new Properties();
        props.setProperty("operationId", checkpoint.operationId());
        props.setProperty("tableName", checkpoint.tableName());
        props.setProperty("processedRows", String.valueOf(checkpoint.processedRows()));
        props.setProperty("totalRows", String.valueOf(checkpoint.totalRows()));
        props.setProperty("lastProcessedId", checkpoint.lastProcessedId() != null 
            ? checkpoint.lastProcessedId() : "");
        props.setProperty("outputPath", checkpoint.outputPath().toString());
        props.setProperty("timestamp", checkpoint.timestamp().format(TIMESTAMP_FORMAT));
        props.setProperty("status", checkpoint.status().name());
        
        if (checkpoint.additionalData() != null) {
            for (var entry : checkpoint.additionalData().entrySet()) {
                props.setProperty("data." + entry.getKey(), entry.getValue());
            }
        }
        
        try (OutputStream out = Files.newOutputStream(checkpointFile)) {
            props.store(out, "Export checkpoint");
        }
    }
    
    /**
     * Loads a checkpoint for an operation.
     *
     * @param operationId unique identifier for the operation
     * @return the checkpoint, or null if not found
     * @throws IOException if loading fails
     */
    public Checkpoint loadCheckpoint(String operationId) throws IOException {
        Path checkpointFile = getCheckpointPath(operationId);
        
        if (!Files.exists(checkpointFile)) {
            return null;
        }
        
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(checkpointFile)) {
            props.load(in);
        }
        
        java.util.Map<String, String> additionalData = new java.util.HashMap<>();
        for (String key : props.stringPropertyNames()) {
            if (key.startsWith("data.")) {
                additionalData.put(key.substring(5), props.getProperty(key));
            }
        }
        
        String lastProcessedId = props.getProperty("lastProcessedId");
        
        return new Checkpoint(
            props.getProperty("operationId"),
            props.getProperty("tableName"),
            Long.parseLong(props.getProperty("processedRows")),
            Long.parseLong(props.getProperty("totalRows")),
            lastProcessedId.isEmpty() ? null : lastProcessedId,
            Path.of(props.getProperty("outputPath")),
            LocalDateTime.parse(props.getProperty("timestamp"), TIMESTAMP_FORMAT),
            CheckpointStatus.valueOf(props.getProperty("status")),
            additionalData.isEmpty() ? null : additionalData
        );
    }
    
    /**
     * Checks if a checkpoint exists for an operation.
     *
     * @param operationId unique identifier for the operation
     * @return true if checkpoint exists
     */
    public boolean hasCheckpoint(String operationId) {
        return Files.exists(getCheckpointPath(operationId));
    }
    
    /**
     * Deletes a checkpoint.
     *
     * @param operationId unique identifier for the operation
     * @throws IOException if deletion fails
     */
    public void deleteCheckpoint(String operationId) throws IOException {
        Path checkpointFile = getCheckpointPath(operationId);
        Files.deleteIfExists(checkpointFile);
    }
    
    /**
     * Lists all checkpoints.
     *
     * @return list of operation IDs with checkpoints
     * @throws IOException if listing fails
     */
    public java.util.List<String> listCheckpoints() throws IOException {
        if (!Files.exists(checkpointDir)) {
            return java.util.Collections.emptyList();
        }
        
        try (var stream = Files.list(checkpointDir)) {
            return stream
                .filter(p -> p.toString().endsWith(CHECKPOINT_EXTENSION))
                .map(p -> {
                    String filename = p.getFileName().toString();
                    return filename.substring(0, filename.length() - CHECKPOINT_EXTENSION.length());
                })
                .toList();
        }
    }
    
    /**
     * Generates a unique operation ID.
     *
     * @param tableName the table name
     * @param operation the operation type (export/import)
     * @return unique operation ID
     */
    public static String generateOperationId(String tableName, String operation) {
        return String.format("%s_%s_%d", operation, tableName, System.currentTimeMillis());
    }
    
    private Path getCheckpointPath(String operationId) {
        return checkpointDir.resolve(operationId + CHECKPOINT_EXTENSION);
    }
    
    /**
     * Checkpoint data record.
     */
    public record Checkpoint(
        String operationId,
        String tableName,
        long processedRows,
        long totalRows,
        String lastProcessedId,
        Path outputPath,
        LocalDateTime timestamp,
        CheckpointStatus status,
        java.util.Map<String, String> additionalData
    ) {
        public double getProgress() {
            return totalRows > 0 ? (processedRows * 100.0 / totalRows) : 0;
        }
        
        public boolean isComplete() {
            return status == CheckpointStatus.COMPLETED;
        }
        
        public boolean canResume() {
            return status == CheckpointStatus.IN_PROGRESS || status == CheckpointStatus.PAUSED;
        }
    }
    
    /**
     * Checkpoint status enum.
     */
    public enum CheckpointStatus {
        IN_PROGRESS,
        PAUSED,
        COMPLETED,
        FAILED
    }
}

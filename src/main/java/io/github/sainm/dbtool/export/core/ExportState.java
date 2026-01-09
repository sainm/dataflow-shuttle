package io.github.sainm.dbtool.export.core;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

/**
 * Sealed interface representing export operation states using Java 21 sealed types.
 * Implements State pattern with pattern matching support.
 */
public sealed interface ExportState permits 
    ExportState.NotStarted,
    ExportState.InProgress,
    ExportState.Paused,
    ExportState.Completed,
    ExportState.Failed {

    String operationId();
    String tableName();
    LocalDateTime timestamp();

    /**
     * Check if the export can be resumed.
     */
    default boolean canResume() {
        return switch (this) {
            case InProgress ip -> true;
            case Paused p -> true;
            default -> false;
        };
    }

    /**
     * Check if the export is terminal (completed or failed).
     */
    default boolean isTerminal() {
        return switch (this) {
            case Completed c -> true;
            case Failed f -> true;
            default -> false;
        };
    }

    /**
     * Get progress percentage using pattern matching.
     */
    default double progressPercent() {
        return switch (this) {
            case NotStarted ns -> 0.0;
            case InProgress ip -> 
                ip.totalRows() > 0 ? (ip.processedRows() * 100.0) / ip.totalRows() : 0.0;
            case Paused p -> 
                p.totalRows() > 0 ? (p.processedRows() * 100.0) / p.totalRows() : 0.0;
            case Completed c -> 100.0;
            case Failed f -> 
                f.totalRows() > 0 ? (f.processedRows() * 100.0) / f.totalRows() : 0.0;
        };
    }

    // State implementations as records

    record NotStarted(
        String operationId,
        String tableName,
        LocalDateTime timestamp
    ) implements ExportState {
        public NotStarted(String operationId, String tableName) {
            this(operationId, tableName, LocalDateTime.now());
        }
    }

    record InProgress(
        String operationId,
        String tableName,
        LocalDateTime timestamp,
        long processedRows,
        long totalRows,
        String lastProcessedKey,
        Path outputPath,
        Map<String, String> metadata
    ) implements ExportState {
        
        public InProgress withProgress(long newProcessedRows, String newLastKey) {
            return new InProgress(
                operationId, tableName, LocalDateTime.now(),
                newProcessedRows, totalRows, newLastKey, outputPath, metadata
            );
        }
    }

    record Paused(
        String operationId,
        String tableName,
        LocalDateTime timestamp,
        long processedRows,
        long totalRows,
        String lastProcessedKey,
        Path outputPath,
        Map<String, String> metadata
    ) implements ExportState {
        
        public static Paused from(InProgress state) {
            return new Paused(
                state.operationId(), state.tableName(), LocalDateTime.now(),
                state.processedRows(), state.totalRows(), state.lastProcessedKey(),
                state.outputPath(), state.metadata()
            );
        }
    }

    record Completed(
        String operationId,
        String tableName,
        LocalDateTime timestamp,
        long totalRows,
        Path outputPath,
        String checksum,
        java.time.Duration duration
    ) implements ExportState {}

    record Failed(
        String operationId,
        String tableName,
        LocalDateTime timestamp,
        long processedRows,
        long totalRows,
        String lastProcessedKey,
        Path outputPath,
        String errorMessage,
        Optional<Throwable> cause
    ) implements ExportState {
        
        public Failed(String operationId, String tableName, long processedRows, 
                     long totalRows, String lastProcessedKey, Path outputPath,
                     String errorMessage, Throwable cause) {
            this(operationId, tableName, LocalDateTime.now(), processedRows, totalRows,
                 lastProcessedKey, outputPath, errorMessage, Optional.ofNullable(cause));
        }
    }
}

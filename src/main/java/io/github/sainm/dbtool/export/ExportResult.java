package io.github.sainm.dbtool.export;

import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Result of an export operation.
 * Requirements: 2.1, 2.7 - Export result information
 */
public record ExportResult(
    boolean success,
    long rowCount,
    Path outputPath,
    String checksum,
    LocalDateTime timestamp,
    Duration duration,
    String errorMessage
) {
    /**
     * Create a successful export result.
     */
    public static ExportResult success(long rowCount, Path outputPath, String checksum, Duration duration) {
        return new ExportResult(
            true, rowCount, outputPath, checksum,
            LocalDateTime.now(), duration, null
        );
    }

    /**
     * Create a failed export result.
     */
    public static ExportResult failure(String errorMessage, long rowsProcessed, Duration duration) {
        return new ExportResult(
            false, rowsProcessed, null, null,
            LocalDateTime.now(), duration, errorMessage
        );
    }

    /**
     * Create a failed export result with output path (partial export).
     */
    public static ExportResult failure(String errorMessage, long rowsProcessed, Path outputPath, Duration duration) {
        return new ExportResult(
            false, rowsProcessed, outputPath, null,
            LocalDateTime.now(), duration, errorMessage
        );
    }
}

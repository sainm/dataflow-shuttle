package io.github.sainm.dbtool.migrate;

import java.time.Duration;

/**
 * Result of a migration operation.
 * Requirements: 9.1 - Migration result information
 */
public record MigrationResult(
    String tableName,
    boolean success,
    long rowsMigrated,
    Duration duration,
    String errorMessage
) {
    /**
     * Create a successful migration result.
     */
    public static MigrationResult success(String tableName, long rowsMigrated, Duration duration) {
        return new MigrationResult(tableName, true, rowsMigrated, duration, null);
    }

    /**
     * Create a failed migration result.
     */
    public static MigrationResult failure(String tableName, String errorMessage, Duration duration) {
        return new MigrationResult(tableName, false, 0, duration, errorMessage);
    }

    /**
     * Create a partial migration result.
     */
    public static MigrationResult partial(String tableName, long rowsMigrated, String errorMessage, Duration duration) {
        return new MigrationResult(tableName, false, rowsMigrated, duration, errorMessage);
    }
}

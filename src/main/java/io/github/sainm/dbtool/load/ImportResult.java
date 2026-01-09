package io.github.sainm.dbtool.load;

import java.time.Duration;
import java.util.Collections;
import java.util.List;

/**
 * Result of an import operation.
 * Requirements: 3.6, 3.7 - Import result information
 */
public record ImportResult(
    boolean success,
    long rowsInserted,
    long rowsFailed,
    Duration duration,
    List<String> errors
) {
    public ImportResult {
        if (errors == null) {
            errors = Collections.emptyList();
        }
    }

    /**
     * Create a successful import result.
     */
    public static ImportResult success(long rowsInserted, Duration duration) {
        return new ImportResult(true, rowsInserted, 0, duration, Collections.emptyList());
    }

    /**
     * Create a partially successful import result.
     */
    public static ImportResult partial(long rowsInserted, long rowsFailed, Duration duration, List<String> errors) {
        return new ImportResult(rowsInserted > 0, rowsInserted, rowsFailed, duration, errors);
    }

    /**
     * Create a failed import result.
     */
    public static ImportResult failure(String errorMessage, Duration duration) {
        return new ImportResult(false, 0, 0, duration, List.of(errorMessage));
    }

    /**
     * Create a failed import result with partial progress.
     */
    public static ImportResult failure(long rowsInserted, long rowsFailed, Duration duration, List<String> errors) {
        return new ImportResult(false, rowsInserted, rowsFailed, duration, errors);
    }
}

package io.github.sainm.dbtool.cli;

import io.github.sainm.dbtool.io.ProgressTracker;
import io.github.sainm.dbtool.io.ProgressTracker.ProgressInfo;

import java.io.PrintStream;
import java.util.function.Consumer;

/**
 * CLI-specific progress display wrapper for ProgressTracker.
 * Requirements: 5.3 - Display progress information during long operations
 */
public class CliProgressDisplay {

    private final ProgressTracker tracker;
    private final PrintStream output;
    private final boolean verbose;

    /**
     * Creates a CLI progress display.
     *
     * @param operationName name of the operation
     * @param totalItems total number of items to process
     */
    public CliProgressDisplay(String operationName, long totalItems) {
        this(operationName, totalItems, System.out, false);
    }

    /**
     * Creates a CLI progress display with custom output.
     *
     * @param operationName name of the operation
     * @param totalItems total number of items to process
     * @param output output stream
     * @param verbose enable verbose output
     */
    public CliProgressDisplay(String operationName, long totalItems, 
                              PrintStream output, boolean verbose) {
        this.output = output;
        this.verbose = verbose;
        
        Consumer<ProgressInfo> callback = verbose ? this::verboseCallback : null;
        
        this.tracker = ProgressTracker.builder(operationName, totalItems)
            .output(output)
            .progressCallback(callback)
            .showProgressBar(true)
            .progressBarWidth(40)
            .build();
    }

    /**
     * Updates progress by incrementing processed items by 1.
     */
    public void increment() {
        tracker.increment();
    }

    /**
     * Updates progress by incrementing processed items.
     *
     * @param count number of items processed
     */
    public void increment(long count) {
        tracker.increment(count);
    }

    /**
     * Sets the current progress.
     *
     * @param current current number of processed items
     */
    public void setProgress(long current) {
        tracker.setProgress(current);
    }

    /**
     * Gets current progress information.
     *
     * @return progress info
     */
    public ProgressInfo getProgress() {
        return tracker.getProgress();
    }

    /**
     * Marks the operation as complete.
     */
    public void complete() {
        tracker.complete();
    }

    /**
     * Cancels the operation.
     */
    public void cancel() {
        tracker.cancel();
    }

    /**
     * Checks if the operation was cancelled.
     *
     * @return true if cancelled
     */
    public boolean isCancelled() {
        return tracker.isCancelled();
    }

    /**
     * Gets the underlying ProgressTracker.
     *
     * @return the progress tracker
     */
    public ProgressTracker getTracker() {
        return tracker;
    }

    private void verboseCallback(ProgressInfo info) {
        if (verbose && info.processed() % 1000 == 0) {
            output.printf("%n  [Verbose] Processed %d/%d items (%.1f items/sec)%n",
                info.processed(), info.total(), info.itemsPerSecond());
        }
    }

    /**
     * Creates a builder for CliProgressDisplay.
     *
     * @param operationName the name of the operation
     * @param totalItems total number of items to process
     * @return builder instance
     */
    public static Builder builder(String operationName, long totalItems) {
        return new Builder(operationName, totalItems);
    }

    /**
     * Builder for CliProgressDisplay.
     */
    public static class Builder {
        private final String operationName;
        private final long totalItems;
        private PrintStream output = System.out;
        private boolean verbose = false;

        public Builder(String operationName, long totalItems) {
            this.operationName = operationName;
            this.totalItems = totalItems;
        }

        public Builder output(PrintStream output) {
            this.output = output;
            return this;
        }

        public Builder verbose(boolean verbose) {
            this.verbose = verbose;
            return this;
        }

        public CliProgressDisplay build() {
            return new CliProgressDisplay(operationName, totalItems, output, verbose);
        }
    }

    /**
     * Utility method to display a simple spinner for indeterminate operations.
     */
    public static class Spinner {
        private static final char[] SPINNER_CHARS = {'|', '/', '-', '\\'};
        private final PrintStream output;
        private final String message;
        private int index = 0;
        private volatile boolean running = true;
        private Thread spinnerThread;

        public Spinner(String message) {
            this(message, System.out);
        }

        public Spinner(String message, PrintStream output) {
            this.message = message;
            this.output = output;
        }

        /**
         * Starts the spinner animation.
         */
        public void start() {
            running = true;
            spinnerThread = new Thread(() -> {
                while (running) {
                    output.print("\r" + message + " " + SPINNER_CHARS[index++ % SPINNER_CHARS.length]);
                    output.flush();
                    try {
                        Thread.sleep(100);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            });
            spinnerThread.setDaemon(true);
            spinnerThread.start();
        }

        /**
         * Stops the spinner and displays completion message.
         *
         * @param completionMessage message to display after stopping
         */
        public void stop(String completionMessage) {
            running = false;
            if (spinnerThread != null) {
                try {
                    spinnerThread.join(200);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            output.print("\r" + message + " " + completionMessage + "          \n");
            output.flush();
        }

        /**
         * Stops the spinner with a checkmark.
         */
        public void success() {
            stop("[OK] Done");
        }

        /**
         * Stops the spinner with an error indicator.
         */
        public void fail() {
            stop("[X] Failed");
        }
    }
}

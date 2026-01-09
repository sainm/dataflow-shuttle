package io.github.sainm.dbtool.io;

import java.io.PrintStream;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Tracks and displays progress for long-running operations.
 */
public class ProgressTracker {
    
    private final String operationName;
    private final long totalItems;
    private final AtomicLong processedItems;
    private final Instant startTime;
    private final PrintStream output;
    private final Consumer<ProgressInfo> progressCallback;
    private final boolean showProgressBar;
    private final int progressBarWidth;
    
    private volatile boolean cancelled;
    private Instant lastUpdateTime;
    private static final long MIN_UPDATE_INTERVAL_MS = 100;
    
    public ProgressTracker(String operationName, long totalItems) {
        this(operationName, totalItems, System.out, null, true, 50);
    }
    
    public ProgressTracker(String operationName, long totalItems, 
                          PrintStream output, Consumer<ProgressInfo> progressCallback,
                          boolean showProgressBar, int progressBarWidth) {
        this.operationName = operationName;
        this.totalItems = totalItems;
        this.processedItems = new AtomicLong(0);
        this.startTime = Instant.now();
        this.output = output;
        this.progressCallback = progressCallback;
        this.showProgressBar = showProgressBar;
        this.progressBarWidth = progressBarWidth;
        this.cancelled = false;
        this.lastUpdateTime = startTime;
    }
    
    /**
     * Updates progress by incrementing processed items by 1.
     */
    public void increment() {
        increment(1);
    }
    
    /**
     * Updates progress by incrementing processed items.
     *
     * @param count number of items processed
     */
    public void increment(long count) {
        long current = processedItems.addAndGet(count);
        maybeUpdateDisplay(current);
    }
    
    /**
     * Sets the current progress.
     *
     * @param current current number of processed items
     */
    public void setProgress(long current) {
        processedItems.set(current);
        maybeUpdateDisplay(current);
    }
    
    /**
     * Gets current progress information.
     *
     * @return progress info
     */
    public ProgressInfo getProgress() {
        long current = processedItems.get();
        Duration elapsed = Duration.between(startTime, Instant.now());
        double percentage = totalItems > 0 ? (current * 100.0 / totalItems) : 0;
        Duration eta = calculateEta(current, elapsed);
        double itemsPerSecond = elapsed.toMillis() > 0 
            ? (current * 1000.0 / elapsed.toMillis()) : 0;
        
        return new ProgressInfo(
            operationName,
            current,
            totalItems,
            percentage,
            elapsed,
            eta,
            itemsPerSecond
        );
    }
    
    /**
     * Marks the operation as complete.
     */
    public void complete() {
        processedItems.set(totalItems);
        ProgressInfo info = getProgress();
        
        if (showProgressBar && output != null) {
            output.println(); // New line after progress bar
            output.printf("%s completed: %d items in %s (%.1f items/sec)%n",
                operationName, totalItems, formatDuration(info.elapsed()), info.itemsPerSecond());
        }
        
        if (progressCallback != null) {
            progressCallback.accept(info);
        }
    }
    
    /**
     * Cancels the operation.
     */
    public void cancel() {
        this.cancelled = true;
    }
    
    /**
     * Checks if the operation was cancelled.
     *
     * @return true if cancelled
     */
    public boolean isCancelled() {
        return cancelled;
    }
    
    private void maybeUpdateDisplay(long current) {
        Instant now = Instant.now();
        if (Duration.between(lastUpdateTime, now).toMillis() < MIN_UPDATE_INTERVAL_MS 
            && current < totalItems) {
            return;
        }
        lastUpdateTime = now;
        
        ProgressInfo info = getProgress();
        
        if (showProgressBar && output != null) {
            displayProgressBar(info);
        }
        
        if (progressCallback != null) {
            progressCallback.accept(info);
        }
    }
    
    private void displayProgressBar(ProgressInfo info) {
        int completed = (int) (info.percentage() * progressBarWidth / 100);
        int remaining = progressBarWidth - completed;
        
        StringBuilder bar = new StringBuilder("\r");
        bar.append(operationName).append(": [");
        bar.append("=".repeat(Math.max(0, completed)));
        if (remaining > 0) {
            bar.append(">");
            bar.append(" ".repeat(Math.max(0, remaining - 1)));
        }
        bar.append("] ");
        bar.append(String.format("%.1f%% ", info.percentage()));
        bar.append(String.format("(%d/%d) ", info.processed(), info.total()));
        
        if (info.eta() != null && !info.eta().isZero()) {
            bar.append("ETA: ").append(formatDuration(info.eta()));
        }
        
        output.print(bar);
        output.flush();
    }
    
    private Duration calculateEta(long current, Duration elapsed) {
        if (current == 0 || totalItems == 0) {
            return Duration.ZERO;
        }
        
        long remaining = totalItems - current;
        double msPerItem = (double) elapsed.toMillis() / current;
        long etaMs = (long) (remaining * msPerItem);
        
        return Duration.ofMillis(etaMs);
    }
    
    private String formatDuration(Duration duration) {
        long hours = duration.toHours();
        long minutes = duration.toMinutesPart();
        long seconds = duration.toSecondsPart();
        
        if (hours > 0) {
            return String.format("%dh %dm %ds", hours, minutes, seconds);
        } else if (minutes > 0) {
            return String.format("%dm %ds", minutes, seconds);
        } else {
            return String.format("%ds", seconds);
        }
    }
    
    /**
     * Creates a builder for ProgressTracker.
     *
     * @param operationName the name of the operation
     * @param totalItems    total number of items to process
     * @return builder instance
     */
    public static Builder builder(String operationName, long totalItems) {
        return new Builder(operationName, totalItems);
    }
    
    /**
     * Progress information record.
     */
    public record ProgressInfo(
        String operationName,
        long processed,
        long total,
        double percentage,
        Duration elapsed,
        Duration eta,
        double itemsPerSecond
    ) {}
    
    /**
     * Builder for ProgressTracker.
     */
    public static class Builder {
        private final String operationName;
        private final long totalItems;
        private PrintStream output = System.out;
        private Consumer<ProgressInfo> progressCallback;
        private boolean showProgressBar = true;
        private int progressBarWidth = 50;
        
        public Builder(String operationName, long totalItems) {
            this.operationName = operationName;
            this.totalItems = totalItems;
        }
        
        public Builder output(PrintStream output) {
            this.output = output;
            return this;
        }
        
        public Builder progressCallback(Consumer<ProgressInfo> callback) {
            this.progressCallback = callback;
            return this;
        }
        
        public Builder showProgressBar(boolean show) {
            this.showProgressBar = show;
            return this;
        }
        
        public Builder progressBarWidth(int width) {
            this.progressBarWidth = width;
            return this;
        }
        
        public ProgressTracker build() {
            return new ProgressTracker(operationName, totalItems, output, 
                progressCallback, showProgressBar, progressBarWidth);
        }
    }
}

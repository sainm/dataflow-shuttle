package io.github.sainm.dbtool.export;

/**
 * Supported export formats.
 * Requirements: 2.3, 2.4, 2.5 - Support CSV, JSON, SQL formats
 */
public enum ExportFormat {
    CSV(".csv"),
    JSON(".json"),
    SQL(".sql");

    private final String extension;

    ExportFormat(String extension) {
        this.extension = extension;
    }

    public String getExtension() {
        return extension;
    }

    /**
     * Detect format from filename.
     */
    public static ExportFormat fromFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            throw new IllegalArgumentException("Filename cannot be null or blank");
        }
        
        String lower = filename.toLowerCase();
        for (ExportFormat format : values()) {
            if (lower.endsWith(format.extension)) {
                return format;
            }
        }
        throw new IllegalArgumentException("Unknown format for file: " + filename);
    }
}

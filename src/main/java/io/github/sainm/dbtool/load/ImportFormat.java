package io.github.sainm.dbtool.load;

/**
 * Supported import formats.
 * Requirements: 3.1, 3.2, 3.3 - Support CSV, JSON, SQL formats for import
 */
public enum ImportFormat {
    CSV(".csv"),
    JSON(".json"),
    SQL(".sql");

    private final String extension;

    ImportFormat(String extension) {
        this.extension = extension;
    }

    public String getExtension() {
        return extension;
    }

    /**
     * Detect format from filename.
     */
    public static ImportFormat fromFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            throw new IllegalArgumentException("Filename cannot be null or blank");
        }
        
        String lower = filename.toLowerCase();
        for (ImportFormat format : values()) {
            if (lower.endsWith(format.extension)) {
                return format;
            }
        }
        throw new IllegalArgumentException("Unknown format for file: " + filename);
    }
}

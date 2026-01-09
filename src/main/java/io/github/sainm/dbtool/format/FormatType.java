package io.github.sainm.dbtool.format;

/**
 * Supported export/import formats.
 * Requirements: 2.3, 2.4, 2.5 - Support CSV, JSON, SQL formats
 */
public enum FormatType {
    CSV(".csv", "text/csv"),
    JSON(".json", "application/json"),
    SQL(".sql", "application/sql");

    private final String extension;
    private final String mimeType;

    FormatType(String extension, String mimeType) {
        this.extension = extension;
        this.mimeType = mimeType;
    }

    public String getExtension() {
        return extension;
    }

    public String getMimeType() {
        return mimeType;
    }

    /**
     * Detect format type from file extension.
     *
     * @param filename the filename or path
     * @return detected FormatType
     * @throws IllegalArgumentException if extension doesn't match any known format
     */
    public static FormatType fromFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            throw new IllegalArgumentException("Filename cannot be null or blank");
        }
        
        String lowerFilename = filename.toLowerCase();
        for (FormatType type : values()) {
            if (lowerFilename.endsWith(type.extension)) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unknown format for file: " + filename);
    }
}

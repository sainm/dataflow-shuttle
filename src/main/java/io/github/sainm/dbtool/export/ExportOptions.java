package io.github.sainm.dbtool.export;

import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Options for data export operations.
 * Requirements: 2.1, 2.2, 2.3, 2.4, 2.5, 2.6 - Export configuration
 */
public record ExportOptions(
    ExportFormat format,
    Path outputPath,
    String delimiter,
    boolean compress,
    boolean encrypt,
    String encryptionKey,
    String whereClause,
    List<String> excludeColumns,
    Map<String, String> columnMapping,
    List<String> maskColumns,
    int batchSize
) {
    private static final int DEFAULT_BATCH_SIZE = 1000;
    private static final String DEFAULT_DELIMITER = ",";

    public ExportOptions {
        if (format == null) {
            format = ExportFormat.CSV;
        }
        if (delimiter == null || delimiter.isEmpty()) {
            delimiter = DEFAULT_DELIMITER;
        }
        if (batchSize <= 0) {
            batchSize = DEFAULT_BATCH_SIZE;
        }
        if (excludeColumns == null) {
            excludeColumns = Collections.emptyList();
        }
        if (columnMapping == null) {
            columnMapping = Collections.emptyMap();
        }
        if (maskColumns == null) {
            maskColumns = Collections.emptyList();
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private ExportFormat format = ExportFormat.CSV;
        private Path outputPath;
        private String delimiter = DEFAULT_DELIMITER;
        private boolean compress = false;
        private boolean encrypt = false;
        private String encryptionKey;
        private String whereClause;
        private List<String> excludeColumns = Collections.emptyList();
        private Map<String, String> columnMapping = Collections.emptyMap();
        private List<String> maskColumns = Collections.emptyList();
        private int batchSize = DEFAULT_BATCH_SIZE;

        public Builder format(ExportFormat format) {
            this.format = format;
            return this;
        }

        public Builder outputPath(Path outputPath) {
            this.outputPath = outputPath;
            return this;
        }

        public Builder delimiter(String delimiter) {
            this.delimiter = delimiter;
            return this;
        }

        public Builder compress(boolean compress) {
            this.compress = compress;
            return this;
        }

        public Builder encrypt(boolean encrypt) {
            this.encrypt = encrypt;
            return this;
        }

        public Builder encryptionKey(String encryptionKey) {
            this.encryptionKey = encryptionKey;
            return this;
        }

        public Builder whereClause(String whereClause) {
            this.whereClause = whereClause;
            return this;
        }

        public Builder excludeColumns(List<String> excludeColumns) {
            this.excludeColumns = excludeColumns != null ? excludeColumns : Collections.emptyList();
            return this;
        }

        public Builder columnMapping(Map<String, String> columnMapping) {
            this.columnMapping = columnMapping != null ? columnMapping : Collections.emptyMap();
            return this;
        }

        public Builder maskColumns(List<String> maskColumns) {
            this.maskColumns = maskColumns != null ? maskColumns : Collections.emptyList();
            return this;
        }

        public Builder batchSize(int batchSize) {
            this.batchSize = batchSize;
            return this;
        }

        public ExportOptions build() {
            return new ExportOptions(
                format, outputPath, delimiter, compress, encrypt,
                encryptionKey, whereClause, excludeColumns, columnMapping,
                maskColumns, batchSize
            );
        }
    }
}

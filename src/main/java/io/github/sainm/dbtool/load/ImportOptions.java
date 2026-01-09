package io.github.sainm.dbtool.load;

import java.util.Collections;
import java.util.Map;

/**
 * Options for data import operations.
 * Requirements: 3.4, 3.5, 3.6, 3.7 - Import configuration
 */
public record ImportOptions(
    ImportFormat format,
    boolean createTable,
    boolean truncateFirst,
    int batchSize,
    boolean useTransaction,
    Map<String, String> columnMapping,
    Map<String, String> typeOverrides
) {
    private static final int DEFAULT_BATCH_SIZE = 500;

    public ImportOptions {
        if (format == null) {
            format = ImportFormat.CSV;
        }
        if (batchSize <= 0) {
            batchSize = DEFAULT_BATCH_SIZE;
        }
        if (columnMapping == null) {
            columnMapping = Collections.emptyMap();
        }
        if (typeOverrides == null) {
            typeOverrides = Collections.emptyMap();
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private ImportFormat format = ImportFormat.CSV;
        private boolean createTable = false;
        private boolean truncateFirst = false;
        private int batchSize = DEFAULT_BATCH_SIZE;
        private boolean useTransaction = true;
        private Map<String, String> columnMapping = Collections.emptyMap();
        private Map<String, String> typeOverrides = Collections.emptyMap();

        public Builder format(ImportFormat format) {
            this.format = format;
            return this;
        }

        public Builder createTable(boolean createTable) {
            this.createTable = createTable;
            return this;
        }

        public Builder truncateFirst(boolean truncateFirst) {
            this.truncateFirst = truncateFirst;
            return this;
        }

        public Builder batchSize(int batchSize) {
            this.batchSize = batchSize;
            return this;
        }

        public Builder useTransaction(boolean useTransaction) {
            this.useTransaction = useTransaction;
            return this;
        }

        public Builder columnMapping(Map<String, String> columnMapping) {
            this.columnMapping = columnMapping != null ? columnMapping : Collections.emptyMap();
            return this;
        }

        public Builder typeOverrides(Map<String, String> typeOverrides) {
            this.typeOverrides = typeOverrides != null ? typeOverrides : Collections.emptyMap();
            return this;
        }

        public ImportOptions build() {
            return new ImportOptions(
                format, createTable, truncateFirst, batchSize,
                useTransaction, columnMapping, typeOverrides
            );
        }
    }
}

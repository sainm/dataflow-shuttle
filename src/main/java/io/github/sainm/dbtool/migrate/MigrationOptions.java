package io.github.sainm.dbtool.migrate;

import io.github.sainm.dbtool.config.ConnectionConfig;

/**
 * Options for migration operations.
 * Requirements: 9.1, 9.3, 9.4 - Migration configuration
 */
public record MigrationOptions(
    ConnectionConfig sourceConfig,
    ConnectionConfig targetConfig,
    boolean includeSchema,
    boolean includeData,
    boolean includeIndexes,
    int parallelism,
    int batchSize
) {
    private static final int DEFAULT_PARALLELISM = 4;
    private static final int DEFAULT_BATCH_SIZE = 1000;

    public MigrationOptions {
        if (parallelism <= 0) {
            parallelism = DEFAULT_PARALLELISM;
        }
        if (batchSize <= 0) {
            batchSize = DEFAULT_BATCH_SIZE;
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private ConnectionConfig sourceConfig;
        private ConnectionConfig targetConfig;
        private boolean includeSchema = true;
        private boolean includeData = true;
        private boolean includeIndexes = true;
        private int parallelism = DEFAULT_PARALLELISM;
        private int batchSize = DEFAULT_BATCH_SIZE;

        public Builder sourceConfig(ConnectionConfig sourceConfig) {
            this.sourceConfig = sourceConfig;
            return this;
        }

        public Builder targetConfig(ConnectionConfig targetConfig) {
            this.targetConfig = targetConfig;
            return this;
        }

        public Builder includeSchema(boolean includeSchema) {
            this.includeSchema = includeSchema;
            return this;
        }

        public Builder includeData(boolean includeData) {
            this.includeData = includeData;
            return this;
        }

        public Builder includeIndexes(boolean includeIndexes) {
            this.includeIndexes = includeIndexes;
            return this;
        }

        public Builder parallelism(int parallelism) {
            this.parallelism = parallelism;
            return this;
        }

        public Builder batchSize(int batchSize) {
            this.batchSize = batchSize;
            return this;
        }

        public MigrationOptions build() {
            return new MigrationOptions(
                sourceConfig, targetConfig, includeSchema, includeData,
                includeIndexes, parallelism, batchSize
            );
        }
    }
}

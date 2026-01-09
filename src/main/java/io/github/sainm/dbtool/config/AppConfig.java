package io.github.sainm.dbtool.config;

import io.github.sainm.dbtool.datasource.DatabaseType;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Application configuration model.
 * Requirements: 4.1 - Support YAML configuration files for database connections
 * Requirements: 4.2 - Support programmatic configuration through builder pattern
 */
public record AppConfig(
    Map<String, DatabaseConfig> databases,
    ExportConfig export,
    ImportConfig import_,
    LoggingConfig logging
) {
    public AppConfig {
        databases = databases != null ? Map.copyOf(databases) : Map.of();
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * Database connection configuration section.
     */
    public record DatabaseConfig(
        String url,
        String username,
        String password,
        String driver,
        DatabaseType type,
        PoolSettings pool
    ) {
        public static Builder builder() {
            return new Builder();
        }

        /**
         * Converts to ConnectionConfig for use with DataSourceManager.
         */
        public ConnectionConfig toConnectionConfig() {
            PoolConfig poolConfig = null;
            boolean usePool = false;
            
            if (pool != null && pool.enabled()) {
                usePool = true;
                poolConfig = PoolConfig.builder()
                    .minimumIdle(pool.minIdle())
                    .maximumPoolSize(pool.maxSize())
                    .build();
            }
            
            return ConnectionConfig.builder()
                .url(url)
                .username(username)
                .password(password)
                .driverClassName(driver)
                .databaseType(type)
                .usePool(usePool)
                .poolConfig(poolConfig)
                .build();
        }

        public static class Builder {
            private String url;
            private String username;
            private String password;
            private String driver;
            private DatabaseType type;
            private PoolSettings pool;

            public Builder url(String url) {
                this.url = url;
                return this;
            }

            public Builder username(String username) {
                this.username = username;
                return this;
            }

            public Builder password(String password) {
                this.password = password;
                return this;
            }

            public Builder driver(String driver) {
                this.driver = driver;
                return this;
            }

            public Builder type(DatabaseType type) {
                this.type = type;
                return this;
            }

            public Builder pool(PoolSettings pool) {
                this.pool = pool;
                return this;
            }

            public DatabaseConfig build() {
                return new DatabaseConfig(url, username, password, driver, type, pool);
            }
        }
    }

    /**
     * Pool settings within database configuration.
     */
    public record PoolSettings(
        boolean enabled,
        int minIdle,
        int maxSize
    ) {
        public PoolSettings {
            if (minIdle < 0) minIdle = 5;
            if (maxSize < 1) maxSize = 20;
        }

        public static Builder builder() {
            return new Builder();
        }

        public static class Builder {
            private boolean enabled = true;
            private int minIdle = 5;
            private int maxSize = 20;

            public Builder enabled(boolean enabled) {
                this.enabled = enabled;
                return this;
            }

            public Builder minIdle(int minIdle) {
                this.minIdle = minIdle;
                return this;
            }

            public Builder maxSize(int maxSize) {
                this.maxSize = maxSize;
                return this;
            }

            public PoolSettings build() {
                return new PoolSettings(enabled, minIdle, maxSize);
            }
        }
    }

    /**
     * Export configuration section.
     */
    public record ExportConfig(
        String defaultFormat,
        int batchSize,
        boolean compress
    ) {
        public ExportConfig {
            if (defaultFormat == null) defaultFormat = "CSV";
            if (batchSize <= 0) batchSize = 1000;
        }

        public static Builder builder() {
            return new Builder();
        }

        public static class Builder {
            private String defaultFormat = "CSV";
            private int batchSize = 1000;
            private boolean compress = false;

            public Builder defaultFormat(String defaultFormat) {
                this.defaultFormat = defaultFormat;
                return this;
            }

            public Builder batchSize(int batchSize) {
                this.batchSize = batchSize;
                return this;
            }

            public Builder compress(boolean compress) {
                this.compress = compress;
                return this;
            }

            public ExportConfig build() {
                return new ExportConfig(defaultFormat, batchSize, compress);
            }
        }
    }

    /**
     * Import configuration section.
     */
    public record ImportConfig(
        int batchSize,
        boolean useTransaction
    ) {
        public ImportConfig {
            if (batchSize <= 0) batchSize = 500;
        }

        public static Builder builder() {
            return new Builder();
        }

        public static class Builder {
            private int batchSize = 500;
            private boolean useTransaction = true;

            public Builder batchSize(int batchSize) {
                this.batchSize = batchSize;
                return this;
            }

            public Builder useTransaction(boolean useTransaction) {
                this.useTransaction = useTransaction;
                return this;
            }

            public ImportConfig build() {
                return new ImportConfig(batchSize, useTransaction);
            }
        }
    }

    /**
     * Logging configuration section.
     */
    public record LoggingConfig(
        String level,
        String file
    ) {
        public LoggingConfig {
            if (level == null) level = "INFO";
        }

        public static Builder builder() {
            return new Builder();
        }

        public static class Builder {
            private String level = "INFO";
            private String file;

            public Builder level(String level) {
                this.level = level;
                return this;
            }

            public Builder file(String file) {
                this.file = file;
                return this;
            }

            public LoggingConfig build() {
                return new LoggingConfig(level, file);
            }
        }
    }

    public static class Builder {
        private Map<String, DatabaseConfig> databases = new HashMap<>();
        private ExportConfig export;
        private ImportConfig import_;
        private LoggingConfig logging;

        public Builder database(String name, DatabaseConfig config) {
            this.databases.put(name, config);
            return this;
        }

        public Builder databases(Map<String, DatabaseConfig> databases) {
            this.databases = new HashMap<>(databases);
            return this;
        }

        public Builder export(ExportConfig export) {
            this.export = export;
            return this;
        }

        public Builder import_(ImportConfig import_) {
            this.import_ = import_;
            return this;
        }

        public Builder logging(LoggingConfig logging) {
            this.logging = logging;
            return this;
        }

        public AppConfig build() {
            return new AppConfig(databases, export, import_, logging);
        }
    }
}

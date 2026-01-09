package io.github.sainm.dbtool.config;

import io.github.sainm.dbtool.datasource.DatabaseType;

import java.util.Objects;

/**
 * Database connection configuration.
 * Requirements: 1.1 - Configure database connections with URL, username, password, driver
 * Requirements: 1.5 - Support multiple database types
 */
public record ConnectionConfig(
    String url,
    String username,
    String password,
    String driverClassName,
    DatabaseType databaseType,
    boolean usePool,
    PoolConfig poolConfig
) {
    /**
     * Creates a ConnectionConfig with validation.
     */
    public ConnectionConfig {
        Objects.requireNonNull(url, "URL cannot be null");
        Objects.requireNonNull(username, "Username cannot be null");
        Objects.requireNonNull(password, "Password cannot be null");
        
        if (url.isBlank()) {
            throw new IllegalArgumentException("URL cannot be blank");
        }
        if (username.isBlank()) {
            throw new IllegalArgumentException("Username cannot be blank");
        }
        
        // Auto-detect database type if not provided
        if (databaseType == null) {
            databaseType = DatabaseType.fromUrl(url);
        }
        
        // Use default driver if not provided
        if (driverClassName == null || driverClassName.isBlank()) {
            driverClassName = databaseType.getDriverClassName();
        }
        
        // Use default pool config if pooling is enabled but no config provided
        if (usePool && poolConfig == null) {
            poolConfig = PoolConfig.DEFAULT;
        }
    }

    /**
     * Builder for creating ConnectionConfig instances.
     */
    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String url;
        private String username;
        private String password;
        private String driverClassName;
        private DatabaseType databaseType;
        private boolean usePool = true;
        private PoolConfig poolConfig;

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

        public Builder driverClassName(String driverClassName) {
            this.driverClassName = driverClassName;
            return this;
        }

        public Builder databaseType(DatabaseType databaseType) {
            this.databaseType = databaseType;
            return this;
        }

        public Builder usePool(boolean usePool) {
            this.usePool = usePool;
            return this;
        }

        public Builder poolConfig(PoolConfig poolConfig) {
            this.poolConfig = poolConfig;
            return this;
        }

        public ConnectionConfig build() {
            return new ConnectionConfig(
                url,
                username,
                password,
                driverClassName,
                databaseType,
                usePool,
                poolConfig
            );
        }
    }
}

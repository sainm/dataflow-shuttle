package io.github.sainm.dbtool.config;

/**
 * Connection pool configuration for HikariCP.
 * Requirements: 1.2 - Support HikariCP connection pooling
 */
public record PoolConfig(
    int minimumIdle,
    int maximumPoolSize,
    long connectionTimeout,
    long idleTimeout,
    long maxLifetime
) {
    /**
     * Default pool configuration with sensible defaults.
     */
    public static final PoolConfig DEFAULT = new PoolConfig(
        5,      // minimumIdle
        20,     // maximumPoolSize
        30000,  // connectionTimeout (30 seconds)
        600000, // idleTimeout (10 minutes)
        1800000 // maxLifetime (30 minutes)
    );

    /**
     * Creates a PoolConfig with validation.
     */
    public PoolConfig {
        if (minimumIdle < 0) {
            throw new IllegalArgumentException("minimumIdle must be >= 0");
        }
        if (maximumPoolSize < 1) {
            throw new IllegalArgumentException("maximumPoolSize must be >= 1");
        }
        if (minimumIdle > maximumPoolSize) {
            throw new IllegalArgumentException("minimumIdle cannot be greater than maximumPoolSize");
        }
        if (connectionTimeout < 0) {
            throw new IllegalArgumentException("connectionTimeout must be >= 0");
        }
        if (idleTimeout < 0) {
            throw new IllegalArgumentException("idleTimeout must be >= 0");
        }
        if (maxLifetime < 0) {
            throw new IllegalArgumentException("maxLifetime must be >= 0");
        }
    }

    /**
     * Builder for creating PoolConfig instances.
     */
    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private int minimumIdle = DEFAULT.minimumIdle();
        private int maximumPoolSize = DEFAULT.maximumPoolSize();
        private long connectionTimeout = DEFAULT.connectionTimeout();
        private long idleTimeout = DEFAULT.idleTimeout();
        private long maxLifetime = DEFAULT.maxLifetime();

        public Builder minimumIdle(int minimumIdle) {
            this.minimumIdle = minimumIdle;
            return this;
        }

        public Builder maximumPoolSize(int maximumPoolSize) {
            this.maximumPoolSize = maximumPoolSize;
            return this;
        }

        public Builder connectionTimeout(long connectionTimeout) {
            this.connectionTimeout = connectionTimeout;
            return this;
        }

        public Builder idleTimeout(long idleTimeout) {
            this.idleTimeout = idleTimeout;
            return this;
        }

        public Builder maxLifetime(long maxLifetime) {
            this.maxLifetime = maxLifetime;
            return this;
        }

        public PoolConfig build() {
            return new PoolConfig(minimumIdle, maximumPoolSize, connectionTimeout, idleTimeout, maxLifetime);
        }
    }
}

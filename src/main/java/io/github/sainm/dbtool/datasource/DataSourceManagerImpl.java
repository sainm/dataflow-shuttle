package io.github.sainm.dbtool.datasource;

import io.github.sainm.dbtool.config.ConnectionConfig;
import io.github.sainm.dbtool.config.PoolConfig;
import io.github.sainm.dbtool.exception.ConnectionException;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Implementation of DataSourceManager using HikariCP for pooled connections.
 * Requirements: 1.1 - Create valid database connections
 * Requirements: 1.2 - Support HikariCP connection pooling
 * Requirements: 1.3 - Support direct JDBC connections
 * Requirements: 1.6 - Properly close existing connections when switching
 */
public class DataSourceManagerImpl implements DataSourceManager {

    private static final Logger logger = LoggerFactory.getLogger(DataSourceManagerImpl.class);

    private HikariDataSource currentDataSource;
    private final List<Connection> directConnections = new ArrayList<>();
    private ConnectionConfig currentConfig;

    @Override
    public DataSource createPooledDataSource(ConnectionConfig config) {
        validateConfig(config);
        
        logger.info("Creating pooled data source for {}", config.databaseType());
        
        try {
            // Load the driver class
            Class.forName(config.driverClassName());
        } catch (ClassNotFoundException e) {
            throw new ConnectionException(
                "JDBC driver not found: " + config.driverClassName(),
                "driverClassName"
            );
        }

        HikariConfig hikariConfig = new HikariConfig();
        hikariConfig.setJdbcUrl(config.url());
        hikariConfig.setUsername(config.username());
        hikariConfig.setPassword(config.password());
        hikariConfig.setDriverClassName(config.driverClassName());

        // Apply pool configuration
        PoolConfig poolConfig = config.poolConfig() != null ? config.poolConfig() : PoolConfig.DEFAULT;
        hikariConfig.setMinimumIdle(poolConfig.minimumIdle());
        hikariConfig.setMaximumPoolSize(poolConfig.maximumPoolSize());
        hikariConfig.setConnectionTimeout(poolConfig.connectionTimeout());
        hikariConfig.setIdleTimeout(poolConfig.idleTimeout());
        hikariConfig.setMaxLifetime(poolConfig.maxLifetime());

        // Set pool name for identification
        hikariConfig.setPoolName("DBTool-" + config.databaseType().name());

        try {
            HikariDataSource dataSource = new HikariDataSource(hikariConfig);
            
            // Close existing data source if any
            closeCurrentDataSource();
            
            this.currentDataSource = dataSource;
            this.currentConfig = config;
            
            logger.info("Pooled data source created successfully for {}", config.databaseType());
            return dataSource;
        } catch (Exception e) {
            String sqlState = null;
            int errorCode = 0;
            if (e.getCause() instanceof SQLException sqlEx) {
                sqlState = sqlEx.getSQLState();
                errorCode = sqlEx.getErrorCode();
            }
            throw new ConnectionException(
                "Failed to create pooled data source: " + e.getMessage(),
                config.url(),
                sqlState,
                errorCode,
                e
            );
        }
    }

    @Override
    public Connection createDirectConnection(ConnectionConfig config) {
        validateConfig(config);
        
        logger.info("Creating direct connection for {}", config.databaseType());
        
        try {
            // Load the driver class
            Class.forName(config.driverClassName());
        } catch (ClassNotFoundException e) {
            throw new ConnectionException(
                "JDBC driver not found: " + config.driverClassName(),
                "driverClassName"
            );
        }

        try {
            Connection connection = DriverManager.getConnection(
                config.url(),
                config.username(),
                config.password()
            );
            
            directConnections.add(connection);
            this.currentConfig = config;
            
            logger.info("Direct connection created successfully for {}", config.databaseType());
            return connection;
        } catch (SQLException e) {
            throw new ConnectionException(
                "Failed to create direct connection: " + e.getMessage(),
                config.url(),
                e.getSQLState(),
                e.getErrorCode(),
                e
            );
        }
    }

    @Override
    public Connection getConnection() {
        if (currentDataSource == null) {
            throw new ConnectionException("No data source configured. Call createPooledDataSource first.");
        }
        
        try {
            return currentDataSource.getConnection();
        } catch (SQLException e) {
            throw new ConnectionException(
                "Failed to get connection from pool: " + e.getMessage(),
                currentConfig != null ? currentConfig.url() : null,
                e.getSQLState(),
                e.getErrorCode(),
                e
            );
        }
    }

    @Override
    public void switchDatabase(ConnectionConfig config) {
        logger.info("Switching database from {} to {}", 
            currentConfig != null ? currentConfig.databaseType() : "none",
            config.databaseType());
        
        // Close all existing connections first (Requirement 1.6)
        close();
        
        // Create new connection based on config
        if (config.usePool()) {
            createPooledDataSource(config);
        } else {
            createDirectConnection(config);
        }
        
        logger.info("Database switched successfully to {}", config.databaseType());
    }

    @Override
    public DatabaseType getDatabaseType() {
        return currentConfig != null ? currentConfig.databaseType() : null;
    }

    @Override
    public boolean isConnected() {
        return currentDataSource != null || !directConnections.isEmpty();
    }

    @Override
    public void close() {
        logger.info("Closing all connections");
        
        // Close pooled data source
        closeCurrentDataSource();
        
        // Close all direct connections
        closeDirectConnections();
        
        currentConfig = null;
        
        logger.info("All connections closed");
    }

    private void closeCurrentDataSource() {
        if (currentDataSource != null && !currentDataSource.isClosed()) {
            try {
                currentDataSource.close();
                logger.debug("Pooled data source closed");
            } catch (Exception e) {
                logger.warn("Error closing pooled data source: {}", e.getMessage());
            }
            currentDataSource = null;
        }
    }

    private void closeDirectConnections() {
        for (Connection conn : directConnections) {
            try {
                if (conn != null && !conn.isClosed()) {
                    conn.close();
                    logger.debug("Direct connection closed");
                }
            } catch (SQLException e) {
                logger.warn("Error closing direct connection: {}", e.getMessage());
            }
        }
        directConnections.clear();
    }

    /**
     * Validates the connection configuration.
     * Requirements: 1.4 - Throw descriptive exception with invalid parameter name
     */
    private void validateConfig(ConnectionConfig config) {
        if (config == null) {
            throw new ConnectionException("Connection configuration cannot be null", "config");
        }
        if (config.url() == null) {
            throw new ConnectionException("URL cannot be null", "url");
        }
        if (config.url().isBlank()) {
            throw new ConnectionException("URL cannot be blank", "url");
        }
        if (config.username() == null) {
            throw new ConnectionException("Username cannot be null", "username");
        }
        if (config.username().isBlank()) {
            throw new ConnectionException("Username cannot be blank", "username");
        }
        if (config.password() == null) {
            throw new ConnectionException("Password cannot be null", "password");
        }
        if (config.databaseType() == null) {
            throw new ConnectionException("Database type cannot be null", "databaseType");
        }
        
        // Validate URL format
        if (!isValidJdbcUrl(config.url())) {
            throw new ConnectionException("Invalid JDBC URL format: " + config.url(), "url");
        }
    }

    private boolean isValidJdbcUrl(String url) {
        return url.startsWith("jdbc:");
    }

    /**
     * Gets all tracked direct connections (for testing purposes).
     */
    List<Connection> getDirectConnections() {
        return new ArrayList<>(directConnections);
    }

    /**
     * Gets the current HikariDataSource (for testing purposes).
     */
    HikariDataSource getCurrentDataSource() {
        return currentDataSource;
    }
}

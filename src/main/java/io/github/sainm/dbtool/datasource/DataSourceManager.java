package io.github.sainm.dbtool.datasource;

import io.github.sainm.dbtool.config.ConnectionConfig;

import javax.sql.DataSource;
import java.sql.Connection;

/**
 * Manages database connections and data sources.
 * Requirements: 1.1 - Create valid database connections
 * Requirements: 1.2 - Support HikariCP connection pooling
 * Requirements: 1.3 - Support direct JDBC connections
 * Requirements: 1.6 - Properly close existing connections when switching
 */
public interface DataSourceManager extends AutoCloseable {

    /**
     * Creates a pooled data source using HikariCP.
     *
     * @param config connection configuration
     * @return configured DataSource with connection pooling
     * @throws ConnectionException if configuration is invalid or connection fails
     */
    DataSource createPooledDataSource(ConnectionConfig config);

    /**
     * Creates a direct JDBC connection without pooling.
     *
     * @param config connection configuration
     * @return direct JDBC connection
     * @throws ConnectionException if configuration is invalid or connection fails
     */
    Connection createDirectConnection(ConnectionConfig config);

    /**
     * Gets a connection from the current data source.
     *
     * @return active database connection
     * @throws ConnectionException if no data source is configured or connection fails
     */
    Connection getConnection();

    /**
     * Switches to a new database, closing existing connections first.
     *
     * @param config new connection configuration
     * @throws ConnectionException if switch fails
     */
    void switchDatabase(ConnectionConfig config);

    /**
     * Gets the current database type.
     *
     * @return current DatabaseType or null if not connected
     */
    DatabaseType getDatabaseType();

    /**
     * Checks if the manager has an active data source.
     *
     * @return true if a data source is configured
     */
    boolean isConnected();

    /**
     * Closes all connections and releases resources.
     */
    @Override
    void close();
}

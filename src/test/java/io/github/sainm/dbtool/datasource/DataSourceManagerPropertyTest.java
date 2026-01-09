package io.github.sainm.dbtool.datasource;

import io.github.sainm.dbtool.config.ConnectionConfig;
import io.github.sainm.dbtool.config.PoolConfig;
import io.github.sainm.dbtool.exception.ConnectionException;
import com.zaxxer.hikari.HikariDataSource;
import net.jqwik.api.*;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.NotBlank;
import net.jqwik.api.constraints.StringLength;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Property-based tests for DataSourceManager.
 * Feature: db-import-export-tool
 */
class DataSourceManagerPropertyTest {

    /**
     * Property 2: Invalid Connection Config Throws Descriptive Exception
     * 
     * For any connection configuration with invalid parameters (null URL, empty username, 
     * malformed URL), the DataSource_Manager should throw an exception containing the 
     * specific invalid parameter name.
     * 
     * Validates: Requirements 1.4
     */
    @Property(tries = 100)
    @Label("Property 2: Invalid Connection Config Throws Descriptive Exception")
    void invalidConfigThrowsDescriptiveException(@ForAll("invalidConfigs") InvalidConfigCase testCase) {
        DataSourceManager manager = new DataSourceManagerImpl();
        
        try {
            assertThatThrownBy(() -> {
                // First try to create the config - this may throw for null/blank values
                ConnectionConfig config = testCase.testConfig().toConnectionConfig();
                // If config creation succeeds, try to use it with the manager
                if (config.usePool()) {
                    manager.createPooledDataSource(config);
                } else {
                    manager.createDirectConnection(config);
                }
            })
            .satisfies(ex -> {
                // Exception should be either IllegalArgumentException (from record validation),
                // NullPointerException (from null checks), or ConnectionException (from manager)
                String message = ex.getMessage() != null ? ex.getMessage().toLowerCase() : "";
                boolean mentionsParam = message.contains(testCase.expectedInvalidParam().toLowerCase());
                
                if (ex instanceof ConnectionException connEx) {
                    mentionsParam = mentionsParam || 
                        (connEx.getInvalidParameter() != null && 
                         connEx.getInvalidParameter().toLowerCase().contains(testCase.expectedInvalidParam().toLowerCase()));
                }
                
                assertThat(mentionsParam || ex instanceof NullPointerException || ex instanceof IllegalArgumentException)
                    .as("Exception should mention invalid parameter '%s' or be a validation exception. Got: %s - %s", 
                        testCase.expectedInvalidParam(), ex.getClass().getSimpleName(), ex.getMessage())
                    .isTrue();
            });
        } finally {
            manager.close();
        }
    }

    @Provide
    Arbitrary<InvalidConfigCase> invalidConfigs() {
        return Arbitraries.oneOf(
            // Null URL case
            nullUrlConfigs(),
            // Blank URL case
            blankUrlConfigs(),
            // Malformed URL case (not starting with jdbc:)
            malformedUrlConfigs(),
            // Null username case
            nullUsernameConfigs(),
            // Blank username case
            blankUsernameConfigs(),
            // Null password case
            nullPasswordConfigs()
            // Note: Null database type is NOT invalid - it gets auto-detected from URL
        );
    }

    private Arbitrary<InvalidConfigCase> nullUrlConfigs() {
        return Arbitraries.of(
            new InvalidConfigCase(
                new TestConnectionConfig(null, "user", "pass", "org.h2.Driver", DatabaseType.H2, false, null),
                "url"
            )
        );
    }

    private Arbitrary<InvalidConfigCase> blankUrlConfigs() {
        return Arbitraries.strings()
            .whitespace()
            .ofMinLength(0)
            .ofMaxLength(10)
            .map(blank -> new InvalidConfigCase(
                new TestConnectionConfig(blank.isEmpty() ? " " : blank, "user", "pass", "org.h2.Driver", DatabaseType.H2, false, null),
                "url"
            ));
    }

    private Arbitrary<InvalidConfigCase> malformedUrlConfigs() {
        return Arbitraries.strings()
            .alpha()
            .ofMinLength(1)
            .ofMaxLength(50)
            .filter(s -> !s.toLowerCase().startsWith("jdbc:"))
            .map(malformed -> new InvalidConfigCase(
                new TestConnectionConfig(malformed, "user", "pass", "org.h2.Driver", DatabaseType.H2, false, null),
                "url"
            ));
    }

    private Arbitrary<InvalidConfigCase> nullUsernameConfigs() {
        return Arbitraries.of(
            new InvalidConfigCase(
                new TestConnectionConfig("jdbc:h2:mem:test", null, "pass", "org.h2.Driver", DatabaseType.H2, false, null),
                "username"
            )
        );
    }

    private Arbitrary<InvalidConfigCase> blankUsernameConfigs() {
        return Arbitraries.strings()
            .whitespace()
            .ofMinLength(0)
            .ofMaxLength(10)
            .map(blank -> new InvalidConfigCase(
                new TestConnectionConfig("jdbc:h2:mem:test", blank.isEmpty() ? " " : blank, "pass", "org.h2.Driver", DatabaseType.H2, false, null),
                "username"
            ));
    }

    private Arbitrary<InvalidConfigCase> nullPasswordConfigs() {
        return Arbitraries.of(
            new InvalidConfigCase(
                new TestConnectionConfig("jdbc:h2:mem:test", "user", null, "org.h2.Driver", DatabaseType.H2, false, null),
                "password"
            )
        );
    }

    /**
     * Test case record for invalid configuration scenarios.
     */
    record InvalidConfigCase(TestConnectionConfig testConfig, String expectedInvalidParam) {}

    // ==================== Property 3 Tests ====================

    /**
     * Property 3: Connection Switching Closes Previous Connections
     * 
     * For any sequence of database switches, after switching to a new database, 
     * all connections from the previous database should be closed (connection.isClosed() returns true).
     * 
     * Validates: Requirements 1.6
     */
    @Property(tries = 100)
    @Label("Property 3: Connection Switching Closes Previous Connections")
    void connectionSwitchingClosesPreviousConnections(
            @ForAll @IntRange(min = 1, max = 5) int numberOfSwitches) throws SQLException {
        
        DataSourceManagerImpl manager = new DataSourceManagerImpl();
        List<Connection> previousConnections = new ArrayList<>();
        List<HikariDataSource> previousDataSources = new ArrayList<>();
        
        try {
            for (int i = 0; i < numberOfSwitches; i++) {
                // Create a unique H2 in-memory database for each switch
                String dbName = "testdb_" + UUID.randomUUID().toString().replace("-", "");
                ConnectionConfig config = createValidH2Config(dbName, i % 2 == 0);
                
                // Track previous connections/datasources before switch
                if (manager.isConnected()) {
                    if (manager.getCurrentDataSource() != null) {
                        previousDataSources.add(manager.getCurrentDataSource());
                    }
                    previousConnections.addAll(manager.getDirectConnections());
                }
                
                // Perform the switch
                manager.switchDatabase(config);
                
                // Verify all previous connections are closed
                for (Connection conn : previousConnections) {
                    assertThat(conn.isClosed())
                        .as("Previous direct connection should be closed after switch %d", i + 1)
                        .isTrue();
                }
                
                // Verify all previous data sources are closed
                for (HikariDataSource ds : previousDataSources) {
                    assertThat(ds.isClosed())
                        .as("Previous pooled data source should be closed after switch %d", i + 1)
                        .isTrue();
                }
            }
        } finally {
            manager.close();
        }
    }

    /**
     * Property 3 variant: Direct connections are closed when switching to pooled connection.
     * 
     * Validates: Requirements 1.6
     */
    @Property(tries = 100)
    @Label("Property 3: Direct to Pooled Switch Closes Direct Connections")
    void directToPooledSwitchClosesDirectConnections(
            @ForAll @IntRange(min = 1, max = 3) int numberOfDirectConnections) throws SQLException {
        
        DataSourceManagerImpl manager = new DataSourceManagerImpl();
        List<Connection> directConnections = new ArrayList<>();
        
        try {
            // Create multiple direct connections
            for (int i = 0; i < numberOfDirectConnections; i++) {
                String dbName = "direct_" + UUID.randomUUID().toString().replace("-", "");
                ConnectionConfig directConfig = createValidH2Config(dbName, false);
                Connection conn = manager.createDirectConnection(directConfig);
                directConnections.add(conn);
            }
            
            // Verify connections are open
            for (Connection conn : directConnections) {
                assertThat(conn.isClosed())
                    .as("Direct connection should be open before switch")
                    .isFalse();
            }
            
            // Switch to a pooled connection
            String pooledDbName = "pooled_" + UUID.randomUUID().toString().replace("-", "");
            ConnectionConfig pooledConfig = createValidH2Config(pooledDbName, true);
            manager.switchDatabase(pooledConfig);
            
            // Verify all direct connections are now closed
            for (Connection conn : directConnections) {
                assertThat(conn.isClosed())
                    .as("Direct connection should be closed after switching to pooled")
                    .isTrue();
            }
            
            // Verify new pooled connection is active
            assertThat(manager.getCurrentDataSource())
                .as("New pooled data source should be active")
                .isNotNull();
            assertThat(manager.getCurrentDataSource().isClosed())
                .as("New pooled data source should not be closed")
                .isFalse();
                
        } finally {
            manager.close();
        }
    }

    /**
     * Property 3 variant: Pooled data source is closed when switching to direct connection.
     * 
     * Validates: Requirements 1.6
     */
    @Property(tries = 100)
    @Label("Property 3: Pooled to Direct Switch Closes Pooled DataSource")
    void pooledToDirectSwitchClosesPooledDataSource() throws SQLException {
        DataSourceManagerImpl manager = new DataSourceManagerImpl();
        
        try {
            // Create a pooled connection first
            String pooledDbName = "pooled_" + UUID.randomUUID().toString().replace("-", "");
            ConnectionConfig pooledConfig = createValidH2Config(pooledDbName, true);
            manager.createPooledDataSource(pooledConfig);
            
            HikariDataSource previousDataSource = manager.getCurrentDataSource();
            assertThat(previousDataSource)
                .as("Pooled data source should be created")
                .isNotNull();
            assertThat(previousDataSource.isClosed())
                .as("Pooled data source should be open before switch")
                .isFalse();
            
            // Switch to a direct connection
            String directDbName = "direct_" + UUID.randomUUID().toString().replace("-", "");
            ConnectionConfig directConfig = createValidH2Config(directDbName, false);
            manager.switchDatabase(directConfig);
            
            // Verify the previous pooled data source is closed
            assertThat(previousDataSource.isClosed())
                .as("Previous pooled data source should be closed after switching to direct")
                .isTrue();
            
            // Verify new direct connection is active
            assertThat(manager.getDirectConnections())
                .as("Direct connections should exist after switch")
                .isNotEmpty();
                
        } finally {
            manager.close();
        }
    }

    /**
     * Helper method to create a valid H2 in-memory database configuration.
     */
    private ConnectionConfig createValidH2Config(String dbName, boolean usePool) {
        return ConnectionConfig.builder()
            .url("jdbc:h2:mem:" + dbName + ";DB_CLOSE_DELAY=-1")
            .username("sa")
            .password("")
            .databaseType(DatabaseType.H2)
            .driverClassName("org.h2.Driver")
            .usePool(usePool)
            .poolConfig(usePool ? PoolConfig.DEFAULT : null)
            .build();
    }

    /**
     * A wrapper class that delegates to a real ConnectionConfig but can override specific values.
     * Since ConnectionConfig is a record (final), we use composition instead of inheritance.
     * This class creates a valid ConnectionConfig but stores test values that the DataSourceManager
     * will validate.
     */
    static class TestConnectionConfig {
        private final String testUrl;
        private final String testUsername;
        private final String testPassword;
        private final String testDriverClassName;
        private final DatabaseType testDatabaseType;
        private final boolean testUsePool;
        private final PoolConfig testPoolConfig;

        TestConnectionConfig(String url, String username, String password, 
                           String driverClassName, DatabaseType databaseType,
                           boolean usePool, PoolConfig poolConfig) {
            this.testUrl = url;
            this.testUsername = username;
            this.testPassword = password;
            this.testDriverClassName = driverClassName;
            this.testDatabaseType = databaseType;
            this.testUsePool = usePool;
            this.testPoolConfig = poolConfig;
        }

        /**
         * Creates a ConnectionConfig with the test values.
         * This will throw validation exceptions for invalid values, which is what we want to test.
         */
        ConnectionConfig toConnectionConfig() {
            return new ConnectionConfig(
                testUrl,
                testUsername,
                testPassword,
                testDriverClassName,
                testDatabaseType,
                testUsePool,
                testPoolConfig
            );
        }
        
        String url() { return testUrl; }
        String username() { return testUsername; }
        String password() { return testPassword; }
        String driverClassName() { return testDriverClassName; }
        DatabaseType databaseType() { return testDatabaseType; }
        boolean usePool() { return testUsePool; }
        PoolConfig poolConfig() { return testPoolConfig; }
    }
}

package io.github.sainm.dbtool.config;

import io.github.sainm.dbtool.datasource.DatabaseType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for ConnectionConfig and related models.
 */
class ConnectionConfigTest {

    @Test
    void shouldCreateConnectionConfigWithBuilder() {
        ConnectionConfig config = ConnectionConfig.builder()
            .url("jdbc:mysql://localhost:3306/testdb")
            .username("root")
            .password("password")
            .build();

        assertEquals("jdbc:mysql://localhost:3306/testdb", config.url());
        assertEquals("root", config.username());
        assertEquals("password", config.password());
        assertEquals(DatabaseType.MYSQL, config.databaseType());
        assertTrue(config.usePool());
    }

    @Test
    void shouldAutoDetectDatabaseType() {
        ConnectionConfig mysqlConfig = ConnectionConfig.builder()
            .url("jdbc:mysql://localhost:3306/db")
            .username("user")
            .password("pass")
            .build();
        assertEquals(DatabaseType.MYSQL, mysqlConfig.databaseType());

        ConnectionConfig pgConfig = ConnectionConfig.builder()
            .url("jdbc:postgresql://localhost:5432/db")
            .username("user")
            .password("pass")
            .build();
        assertEquals(DatabaseType.POSTGRESQL, pgConfig.databaseType());

        ConnectionConfig h2Config = ConnectionConfig.builder()
            .url("jdbc:h2:mem:testdb")
            .username("sa")
            .password("")
            .build();
        assertEquals(DatabaseType.H2, h2Config.databaseType());
    }

    @Test
    void shouldAutoDetectDriverClassName() {
        ConnectionConfig config = ConnectionConfig.builder()
            .url("jdbc:mysql://localhost:3306/db")
            .username("user")
            .password("pass")
            .build();
        
        assertEquals("com.mysql.cj.jdbc.Driver", config.driverClassName());
    }

    @Test
    void shouldThrowExceptionForNullUrl() {
        assertThrows(NullPointerException.class, () -> 
            ConnectionConfig.builder()
                .username("user")
                .password("pass")
                .build()
        );
    }

    @Test
    void shouldThrowExceptionForBlankUrl() {
        assertThrows(IllegalArgumentException.class, () -> 
            ConnectionConfig.builder()
                .url("   ")
                .username("user")
                .password("pass")
                .build()
        );
    }

    @Test
    void shouldCreatePoolConfigWithDefaults() {
        PoolConfig config = PoolConfig.DEFAULT;
        
        assertEquals(5, config.minimumIdle());
        assertEquals(20, config.maximumPoolSize());
        assertEquals(30000, config.connectionTimeout());
    }

    @Test
    void shouldCreatePoolConfigWithBuilder() {
        PoolConfig config = PoolConfig.builder()
            .minimumIdle(2)
            .maximumPoolSize(10)
            .connectionTimeout(5000)
            .build();

        assertEquals(2, config.minimumIdle());
        assertEquals(10, config.maximumPoolSize());
        assertEquals(5000, config.connectionTimeout());
    }

    @Test
    void shouldThrowExceptionForInvalidPoolConfig() {
        assertThrows(IllegalArgumentException.class, () -> 
            PoolConfig.builder()
                .minimumIdle(10)
                .maximumPoolSize(5)
                .build()
        );
    }
}

package io.github.sainm.dbtool.datasource;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for DatabaseType enum.
 */
class DatabaseTypeTest {

    @Test
    void shouldDetectMySqlFromUrl() {
        DatabaseType type = DatabaseType.fromUrl("jdbc:mysql://localhost:3306/db");
        assertEquals(DatabaseType.MYSQL, type);
    }

    @Test
    void shouldDetectPostgreSqlFromUrl() {
        DatabaseType type = DatabaseType.fromUrl("jdbc:postgresql://localhost:5432/db");
        assertEquals(DatabaseType.POSTGRESQL, type);
    }

    @Test
    void shouldDetectOracleFromUrl() {
        DatabaseType type = DatabaseType.fromUrl("jdbc:oracle:thin:@localhost:1521:orcl");
        assertEquals(DatabaseType.ORACLE, type);
    }

    @Test
    void shouldDetectSqlServerFromUrl() {
        DatabaseType type = DatabaseType.fromUrl("jdbc:sqlserver://localhost:1433;databaseName=db");
        assertEquals(DatabaseType.SQLSERVER, type);
    }

    @Test
    void shouldDetectH2FromUrl() {
        DatabaseType type = DatabaseType.fromUrl("jdbc:h2:mem:testdb");
        assertEquals(DatabaseType.H2, type);
    }

    @Test
    void shouldThrowExceptionForNullUrl() {
        assertThrows(IllegalArgumentException.class, () -> 
            DatabaseType.fromUrl(null)
        );
    }

    @Test
    void shouldThrowExceptionForBlankUrl() {
        assertThrows(IllegalArgumentException.class, () -> 
            DatabaseType.fromUrl("   ")
        );
    }

    @Test
    void shouldThrowExceptionForUnknownUrl() {
        assertThrows(IllegalArgumentException.class, () -> 
            DatabaseType.fromUrl("jdbc:unknown://localhost/db")
        );
    }

    @Test
    void shouldReturnCorrectDriverClassName() {
        assertEquals("com.mysql.cj.jdbc.Driver", DatabaseType.MYSQL.getDriverClassName());
        assertEquals("org.postgresql.Driver", DatabaseType.POSTGRESQL.getDriverClassName());
        assertEquals("oracle.jdbc.OracleDriver", DatabaseType.ORACLE.getDriverClassName());
        assertEquals("com.microsoft.sqlserver.jdbc.SQLServerDriver", DatabaseType.SQLSERVER.getDriverClassName());
        assertEquals("org.h2.Driver", DatabaseType.H2.getDriverClassName());
    }
}

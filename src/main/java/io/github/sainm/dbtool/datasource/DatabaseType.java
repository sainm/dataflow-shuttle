package io.github.sainm.dbtool.datasource;

/**
 * Supported database types.
 * Requirements: 1.5 - Support MySQL, PostgreSQL, Oracle, SQL Server, and H2 databases
 */
public enum DatabaseType {
    MYSQL("com.mysql.cj.jdbc.Driver", "jdbc:mysql://"),
    POSTGRESQL("org.postgresql.Driver", "jdbc:postgresql://"),
    ORACLE("oracle.jdbc.OracleDriver", "jdbc:oracle:thin:@"),
    SQLSERVER("com.microsoft.sqlserver.jdbc.SQLServerDriver", "jdbc:sqlserver://"),
    H2("org.h2.Driver", "jdbc:h2:");

    private final String driverClassName;
    private final String urlPrefix;

    DatabaseType(String driverClassName, String urlPrefix) {
        this.driverClassName = driverClassName;
        this.urlPrefix = urlPrefix;
    }

    public String getDriverClassName() {
        return driverClassName;
    }

    public String getUrlPrefix() {
        return urlPrefix;
    }

    /**
     * Detect database type from JDBC URL.
     *
     * @param url JDBC connection URL
     * @return detected DatabaseType
     * @throws IllegalArgumentException if URL doesn't match any known database type
     */
    public static DatabaseType fromUrl(String url) {
        if (url == null || url.isBlank()) {
            throw new IllegalArgumentException("URL cannot be null or blank");
        }
        
        String lowerUrl = url.toLowerCase();
        for (DatabaseType type : values()) {
            if (lowerUrl.startsWith(type.urlPrefix.toLowerCase())) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unknown database type for URL: " + url);
    }
}

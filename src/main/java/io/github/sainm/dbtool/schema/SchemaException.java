package io.github.sainm.dbtool.schema;

import java.sql.SQLException;

/**
 * Exception thrown when schema operations fail.
 * Requirements: 6.2 - Detailed error messages including SQL state and error codes
 */
public class SchemaException extends RuntimeException {

    private final String tableName;
    private final String sqlState;
    private final int errorCode;

    public SchemaException(String message) {
        super(message);
        this.tableName = null;
        this.sqlState = null;
        this.errorCode = 0;
    }

    public SchemaException(String message, Throwable cause) {
        super(message, cause);
        this.tableName = null;
        if (cause instanceof SQLException sqlEx) {
            this.sqlState = sqlEx.getSQLState();
            this.errorCode = sqlEx.getErrorCode();
        } else {
            this.sqlState = null;
            this.errorCode = 0;
        }
    }

    public SchemaException(String message, String tableName) {
        super(message);
        this.tableName = tableName;
        this.sqlState = null;
        this.errorCode = 0;
    }

    public SchemaException(String message, String tableName, Throwable cause) {
        super(message, cause);
        this.tableName = tableName;
        if (cause instanceof SQLException sqlEx) {
            this.sqlState = sqlEx.getSQLState();
            this.errorCode = sqlEx.getErrorCode();
        } else {
            this.sqlState = null;
            this.errorCode = 0;
        }
    }

    /**
     * Creates a SchemaException from a SQLException with full details.
     */
    public static SchemaException fromSqlException(String message, String tableName, SQLException sqlEx) {
        return new SchemaException(message, tableName, sqlEx);
    }

    public String getTableName() {
        return tableName;
    }

    public String getSqlState() {
        return sqlState;
    }

    public int getErrorCode() {
        return errorCode;
    }

    /**
     * Returns a detailed message including SQL state and error code.
     * Requirements: 6.2 - Detailed error messages
     */
    public String getDetailedMessage() {
        StringBuilder sb = new StringBuilder(super.getMessage());
        if (tableName != null) {
            sb.append(" [table=").append(tableName).append("]");
        }
        if (sqlState != null) {
            sb.append(" [sqlState=").append(sqlState).append("]");
        }
        if (errorCode != 0) {
            sb.append(" [errorCode=").append(errorCode).append("]");
        }
        return sb.toString();
    }

    @Override
    public String getMessage() {
        return getDetailedMessage();
    }
}

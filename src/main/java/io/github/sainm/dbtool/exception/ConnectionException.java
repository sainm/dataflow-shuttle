package io.github.sainm.dbtool.exception;

import java.sql.SQLException;

/**
 * Exception thrown when database connection operations fail.
 * Requirements: 1.4 - Throw descriptive exception with connection details
 * Requirements: 6.2 - Detailed error messages including SQL state and error codes
 */
public class ConnectionException extends RuntimeException {

    private final String url;
    private final String sqlState;
    private final int errorCode;
    private final String invalidParameter;

    public ConnectionException(String message) {
        super(message);
        this.url = null;
        this.sqlState = null;
        this.errorCode = 0;
        this.invalidParameter = null;
    }

    public ConnectionException(String message, Throwable cause) {
        super(message, cause);
        if (cause instanceof SQLException sqlEx) {
            this.sqlState = sqlEx.getSQLState();
            this.errorCode = sqlEx.getErrorCode();
            this.url = null;
        } else {
            this.url = null;
            this.sqlState = null;
            this.errorCode = 0;
        }
        this.invalidParameter = null;
    }

    public ConnectionException(String message, String url, String sqlState, int errorCode) {
        super(message);
        this.url = url;
        this.sqlState = sqlState;
        this.errorCode = errorCode;
        this.invalidParameter = null;
    }

    public ConnectionException(String message, String url, String sqlState, int errorCode, Throwable cause) {
        super(message, cause);
        this.url = url;
        this.sqlState = sqlState;
        this.errorCode = errorCode;
        this.invalidParameter = null;
    }

    public ConnectionException(String message, String invalidParameter) {
        super(message);
        this.url = null;
        this.sqlState = null;
        this.errorCode = 0;
        this.invalidParameter = invalidParameter;
    }

    /**
     * Creates a ConnectionException from a SQLException with full details.
     */
    public static ConnectionException fromSqlException(String message, String url, SQLException sqlEx) {
        return new ConnectionException(
            message,
            url,
            sqlEx.getSQLState(),
            sqlEx.getErrorCode(),
            sqlEx
        );
    }

    public String getUrl() {
        return url;
    }

    public String getSqlState() {
        return sqlState;
    }

    public int getErrorCode() {
        return errorCode;
    }

    public String getInvalidParameter() {
        return invalidParameter;
    }

    /**
     * Returns a detailed message including SQL state and error code.
     * Requirements: 6.2 - Detailed error messages
     */
    public String getDetailedMessage() {
        StringBuilder sb = new StringBuilder(super.getMessage());
        if (url != null) {
            sb.append(" [url=").append(url).append("]");
        }
        if (sqlState != null) {
            sb.append(" [sqlState=").append(sqlState).append("]");
        }
        if (errorCode != 0) {
            sb.append(" [errorCode=").append(errorCode).append("]");
        }
        if (invalidParameter != null) {
            sb.append(" [invalidParameter=").append(invalidParameter).append("]");
        }
        return sb.toString();
    }

    @Override
    public String getMessage() {
        return getDetailedMessage();
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder("ConnectionException{");
        sb.append("message='").append(super.getMessage()).append('\'');
        if (url != null) {
            sb.append(", url='").append(url).append('\'');
        }
        if (sqlState != null) {
            sb.append(", sqlState='").append(sqlState).append('\'');
        }
        if (errorCode != 0) {
            sb.append(", errorCode=").append(errorCode);
        }
        if (invalidParameter != null) {
            sb.append(", invalidParameter='").append(invalidParameter).append('\'');
        }
        sb.append('}');
        return sb.toString();
    }
}

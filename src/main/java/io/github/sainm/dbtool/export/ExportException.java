package io.github.sainm.dbtool.export;

import java.sql.SQLException;

/**
 * Exception thrown when export operations fail.
 * Requirements: 6.2 - Detailed error messages including SQL state and error codes
 */
public class ExportException extends RuntimeException {

    private final String tableName;
    private final long rowsProcessed;
    private final String lastSuccessfulCheckpoint;
    private final String sqlState;
    private final int errorCode;

    public ExportException(String message) {
        super(message);
        this.tableName = null;
        this.rowsProcessed = 0;
        this.lastSuccessfulCheckpoint = null;
        this.sqlState = null;
        this.errorCode = 0;
    }

    public ExportException(String message, Throwable cause) {
        super(message, cause);
        this.tableName = null;
        this.rowsProcessed = 0;
        this.lastSuccessfulCheckpoint = null;
        if (cause instanceof SQLException sqlEx) {
            this.sqlState = sqlEx.getSQLState();
            this.errorCode = sqlEx.getErrorCode();
        } else {
            this.sqlState = null;
            this.errorCode = 0;
        }
    }

    public ExportException(String message, String tableName, long rowsProcessed) {
        super(message);
        this.tableName = tableName;
        this.rowsProcessed = rowsProcessed;
        this.lastSuccessfulCheckpoint = null;
        this.sqlState = null;
        this.errorCode = 0;
    }

    public ExportException(String message, String tableName, long rowsProcessed, Throwable cause) {
        super(message, cause);
        this.tableName = tableName;
        this.rowsProcessed = rowsProcessed;
        this.lastSuccessfulCheckpoint = null;
        if (cause instanceof SQLException sqlEx) {
            this.sqlState = sqlEx.getSQLState();
            this.errorCode = sqlEx.getErrorCode();
        } else {
            this.sqlState = null;
            this.errorCode = 0;
        }
    }

    public ExportException(String message, String tableName, long rowsProcessed, 
                          String lastSuccessfulCheckpoint, Throwable cause) {
        super(message, cause);
        this.tableName = tableName;
        this.rowsProcessed = rowsProcessed;
        this.lastSuccessfulCheckpoint = lastSuccessfulCheckpoint;
        if (cause instanceof SQLException sqlEx) {
            this.sqlState = sqlEx.getSQLState();
            this.errorCode = sqlEx.getErrorCode();
        } else {
            this.sqlState = null;
            this.errorCode = 0;
        }
    }

    /**
     * Creates an ExportException from a SQLException with full details.
     */
    public static ExportException fromSqlException(String message, String tableName, 
                                                    long rowsProcessed, SQLException sqlEx) {
        ExportException ex = new ExportException(message, tableName, rowsProcessed, sqlEx);
        return ex;
    }

    public String getTableName() {
        return tableName;
    }

    public long getRowsProcessed() {
        return rowsProcessed;
    }

    public String getLastSuccessfulCheckpoint() {
        return lastSuccessfulCheckpoint;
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
        if (rowsProcessed > 0) {
            sb.append(" [rowsProcessed=").append(rowsProcessed).append("]");
        }
        if (lastSuccessfulCheckpoint != null) {
            sb.append(" [checkpoint=").append(lastSuccessfulCheckpoint).append("]");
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

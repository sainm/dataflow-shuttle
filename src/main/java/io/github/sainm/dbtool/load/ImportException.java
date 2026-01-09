package io.github.sainm.dbtool.load;

import java.sql.SQLException;
import java.util.Collections;
import java.util.List;

/**
 * Exception thrown when import operations fail.
 * Requirements: 6.2 - Detailed error messages including SQL state and error codes
 */
public class ImportException extends RuntimeException {

    private final String tableName;
    private final long rowsInserted;
    private final long rowsFailed;
    private final List<String> failedRows;
    private final String sqlState;
    private final int errorCode;

    public ImportException(String message) {
        super(message);
        this.tableName = null;
        this.rowsInserted = 0;
        this.rowsFailed = 0;
        this.failedRows = Collections.emptyList();
        this.sqlState = null;
        this.errorCode = 0;
    }

    public ImportException(String message, Throwable cause) {
        super(message, cause);
        this.tableName = null;
        this.rowsInserted = 0;
        this.rowsFailed = 0;
        this.failedRows = Collections.emptyList();
        if (cause instanceof SQLException sqlEx) {
            this.sqlState = sqlEx.getSQLState();
            this.errorCode = sqlEx.getErrorCode();
        } else {
            this.sqlState = null;
            this.errorCode = 0;
        }
    }

    public ImportException(String message, String tableName, long rowsInserted, long rowsFailed) {
        super(message);
        this.tableName = tableName;
        this.rowsInserted = rowsInserted;
        this.rowsFailed = rowsFailed;
        this.failedRows = Collections.emptyList();
        this.sqlState = null;
        this.errorCode = 0;
    }

    public ImportException(String message, String tableName, long rowsInserted, long rowsFailed, Throwable cause) {
        super(message, cause);
        this.tableName = tableName;
        this.rowsInserted = rowsInserted;
        this.rowsFailed = rowsFailed;
        this.failedRows = Collections.emptyList();
        if (cause instanceof SQLException sqlEx) {
            this.sqlState = sqlEx.getSQLState();
            this.errorCode = sqlEx.getErrorCode();
        } else {
            this.sqlState = null;
            this.errorCode = 0;
        }
    }

    public ImportException(String message, String tableName, long rowsInserted, long rowsFailed, 
                          List<String> failedRows, Throwable cause) {
        super(message, cause);
        this.tableName = tableName;
        this.rowsInserted = rowsInserted;
        this.rowsFailed = rowsFailed;
        this.failedRows = failedRows != null ? failedRows : Collections.emptyList();
        if (cause instanceof SQLException sqlEx) {
            this.sqlState = sqlEx.getSQLState();
            this.errorCode = sqlEx.getErrorCode();
        } else {
            this.sqlState = null;
            this.errorCode = 0;
        }
    }

    /**
     * Creates an ImportException from a SQLException with full details.
     */
    public static ImportException fromSqlException(String message, String tableName, 
                                                    long rowsInserted, long rowsFailed, 
                                                    SQLException sqlEx) {
        return new ImportException(message, tableName, rowsInserted, rowsFailed, sqlEx);
    }

    public String getTableName() {
        return tableName;
    }

    public long getRowsInserted() {
        return rowsInserted;
    }

    public long getRowsFailed() {
        return rowsFailed;
    }

    public List<String> getFailedRows() {
        return failedRows;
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
        if (rowsInserted > 0) {
            sb.append(" [rowsInserted=").append(rowsInserted).append("]");
        }
        if (rowsFailed > 0) {
            sb.append(" [rowsFailed=").append(rowsFailed).append("]");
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

package io.github.sainm.dbtool.load;

import io.github.sainm.dbtool.datasource.DataSourceManager;
import io.github.sainm.dbtool.format.CsvHandler;
import io.github.sainm.dbtool.format.FormatHandler;
import io.github.sainm.dbtool.format.JsonHandler;
import io.github.sainm.dbtool.format.SqlHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

/**
 * Implementation of Importer interface.
 * Requirements: 3.1, 3.2, 3.3, 3.4, 3.5 - Import with batch and transaction support
 */
public class ImporterImpl implements Importer {

    private static final Logger logger = LoggerFactory.getLogger(ImporterImpl.class);

    private final DataSourceManager dataSourceManager;

    public ImporterImpl(DataSourceManager dataSourceManager) {
        this.dataSourceManager = Objects.requireNonNull(dataSourceManager, "DataSourceManager cannot be null");
    }

    @Override
    public ImportResult importFromFile(Path filePath, String tableName, ImportOptions options) {
        Objects.requireNonNull(filePath, "File path cannot be null");
        Objects.requireNonNull(tableName, "Table name cannot be null");
        Objects.requireNonNull(options, "Import options cannot be null");

        logger.info("Starting import from file: {} to table: {}", filePath, tableName);

        if (!Files.exists(filePath)) {
            throw new ImportException("File not found: " + filePath);
        }

        ImportFormat format = options.format();
        if (format == null) {
            format = ImportFormat.fromFilename(filePath.toString());
        }

        try (InputStream input = new BufferedInputStream(Files.newInputStream(filePath))) {
            return importFromStream(input, tableName, format, options);
        } catch (IOException e) {
            throw new ImportException("Failed to read file: " + filePath, e);
        }
    }

    @Override
    public ImportResult importFromStream(InputStream stream, String tableName, 
                                         ImportFormat format, ImportOptions options) {
        Objects.requireNonNull(stream, "Input stream cannot be null");
        Objects.requireNonNull(tableName, "Table name cannot be null");
        Objects.requireNonNull(format, "Import format cannot be null");
        Objects.requireNonNull(options, "Import options cannot be null");

        Instant startTime = Instant.now();
        long rowsInserted = 0;
        long rowsFailed = 0;
        List<String> errors = new ArrayList<>();

        try (Connection conn = dataSourceManager.getConnection()) {
            boolean originalAutoCommit = conn.getAutoCommit();
            
            if (options.useTransaction()) {
                conn.setAutoCommit(false);
            }

            try {
                // Truncate table if requested
                if (options.truncateFirst()) {
                    truncateTable(conn, tableName);
                }

                // Create format handler
                FormatHandler<Map<String, Object>> handler = createFormatHandler(format, tableName);

                // Read records using streaming
                Iterator<Map<String, Object>> records = handler.readStreaming(stream);

                // Prepare batch insert
                String insertSql = null;
                PreparedStatement pstmt = null;
                List<String> columns = null;
                int batchCount = 0;

                while (records.hasNext()) {
                    Map<String, Object> record = records.next();

                    // Apply column mapping
                    record = applyColumnMapping(record, options.columnMapping());

                    // Initialize prepared statement on first record
                    if (insertSql == null) {
                        columns = new ArrayList<>(record.keySet());
                        insertSql = buildInsertSql(tableName, columns);
                        pstmt = conn.prepareStatement(insertSql);
                    }

                    try {
                        // Set parameters
                        setParameters(pstmt, columns, record);
                        pstmt.addBatch();
                        batchCount++;

                        // Execute batch when size reached
                        if (batchCount >= options.batchSize()) {
                            int[] results = pstmt.executeBatch();
                            rowsInserted += countSuccessful(results);
                            batchCount = 0;
                        }
                    } catch (SQLException e) {
                        rowsFailed++;
                        errors.add("Row " + (rowsInserted + rowsFailed) + ": " + e.getMessage());
                        logger.warn("Failed to insert row: {}", e.getMessage());
                    }
                }

                // Execute remaining batch
                if (pstmt != null && batchCount > 0) {
                    int[] results = pstmt.executeBatch();
                    rowsInserted += countSuccessful(results);
                }

                if (pstmt != null) {
                    pstmt.close();
                }

                // Commit transaction
                if (options.useTransaction()) {
                    conn.commit();
                }

                Duration duration = Duration.between(startTime, Instant.now());
                logger.info("Import completed: {} rows inserted, {} failed in {}", 
                           rowsInserted, rowsFailed, duration);

                if (rowsFailed > 0) {
                    return ImportResult.partial(rowsInserted, rowsFailed, duration, errors);
                }
                return ImportResult.success(rowsInserted, duration);

            } catch (SQLException e) {
                // Rollback on failure
                if (options.useTransaction()) {
                    try {
                        conn.rollback();
                        logger.info("Transaction rolled back due to error");
                    } catch (SQLException rollbackEx) {
                        logger.error("Failed to rollback transaction", rollbackEx);
                    }
                }

                Duration duration = Duration.between(startTime, Instant.now());
                String errorMsg = String.format("Import failed: %s (SQLState: %s, ErrorCode: %d)",
                    e.getMessage(), e.getSQLState(), e.getErrorCode());
                logger.error(errorMsg, e);
                
                throw new ImportException(errorMsg, tableName, rowsInserted, rowsFailed, e);

            } finally {
                if (options.useTransaction()) {
                    conn.setAutoCommit(originalAutoCommit);
                }
            }

        } catch (SQLException e) {
            Duration duration = Duration.between(startTime, Instant.now());
            throw new ImportException("Database connection error: " + e.getMessage(), e);
        }
    }

    @Override
    public ImportResult executeSqlFile(Path sqlFilePath) {
        Objects.requireNonNull(sqlFilePath, "SQL file path cannot be null");

        logger.info("Executing SQL file: {}", sqlFilePath);

        if (!Files.exists(sqlFilePath)) {
            throw new ImportException("SQL file not found: " + sqlFilePath);
        }

        Instant startTime = Instant.now();
        long statementsExecuted = 0;
        List<String> errors = new ArrayList<>();

        try (Connection conn = dataSourceManager.getConnection();
             BufferedReader reader = Files.newBufferedReader(sqlFilePath)) {

            conn.setAutoCommit(false);

            try (Statement stmt = conn.createStatement()) {
                StringBuilder currentStatement = new StringBuilder();
                String line;

                while ((line = reader.readLine()) != null) {
                    line = line.trim();

                    // Skip empty lines and comments
                    if (line.isEmpty() || line.startsWith("--") || line.startsWith("#")) {
                        continue;
                    }

                    currentStatement.append(line).append(" ");

                    // Execute when statement is complete
                    if (line.endsWith(";")) {
                        String sql = currentStatement.toString().trim();
                        if (!sql.isEmpty()) {
                            try {
                                stmt.execute(sql);
                                statementsExecuted++;
                            } catch (SQLException e) {
                                errors.add("Statement " + statementsExecuted + ": " + e.getMessage());
                                logger.warn("Failed to execute SQL: {}", e.getMessage());
                            }
                        }
                        currentStatement = new StringBuilder();
                    }
                }

                conn.commit();

                Duration duration = Duration.between(startTime, Instant.now());
                logger.info("SQL file executed: {} statements in {}", statementsExecuted, duration);

                if (!errors.isEmpty()) {
                    return ImportResult.partial(statementsExecuted, errors.size(), duration, errors);
                }
                return ImportResult.success(statementsExecuted, duration);

            } catch (SQLException e) {
                conn.rollback();
                Duration duration = Duration.between(startTime, Instant.now());
                throw new ImportException("SQL execution failed: " + e.getMessage(), e);
            }

        } catch (IOException e) {
            throw new ImportException("Failed to read SQL file: " + sqlFilePath, e);
        } catch (SQLException e) {
            throw new ImportException("Database connection error: " + e.getMessage(), e);
        }
    }

    private void truncateTable(Connection conn, String tableName) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("TRUNCATE TABLE " + tableName);
            logger.info("Truncated table: {}", tableName);
        }
    }

    private FormatHandler<Map<String, Object>> createFormatHandler(ImportFormat format, String tableName) {
        return switch (format) {
            case CSV -> new CsvHandler();
            case JSON -> new JsonHandler();
            case SQL -> new SqlHandler(tableName);
        };
    }

    private Map<String, Object> applyColumnMapping(Map<String, Object> record, Map<String, String> mapping) {
        if (mapping.isEmpty()) {
            return record;
        }

        Map<String, Object> mapped = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : record.entrySet()) {
            String newKey = mapping.getOrDefault(entry.getKey(), entry.getKey());
            mapped.put(newKey, entry.getValue());
        }
        return mapped;
    }

    private String buildInsertSql(String tableName, List<String> columns) {
        StringBuilder sql = new StringBuilder("INSERT INTO ");
        sql.append(tableName).append(" (");
        
        for (int i = 0; i < columns.size(); i++) {
            if (i > 0) sql.append(", ");
            sql.append(columns.get(i));
        }
        
        sql.append(") VALUES (");
        
        for (int i = 0; i < columns.size(); i++) {
            if (i > 0) sql.append(", ");
            sql.append("?");
        }
        
        sql.append(")");
        return sql.toString();
    }

    private void setParameters(PreparedStatement pstmt, List<String> columns, 
                              Map<String, Object> record) throws SQLException {
        for (int i = 0; i < columns.size(); i++) {
            Object value = record.get(columns.get(i));
            pstmt.setObject(i + 1, value);
        }
    }

    private int countSuccessful(int[] results) {
        int count = 0;
        for (int result : results) {
            if (result >= 0 || result == Statement.SUCCESS_NO_INFO) {
                count++;
            }
        }
        return count;
    }
}

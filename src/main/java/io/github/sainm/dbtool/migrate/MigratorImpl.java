package io.github.sainm.dbtool.migrate;

import io.github.sainm.dbtool.datasource.DataSourceManager;
import io.github.sainm.dbtool.datasource.DataSourceManagerImpl;
import io.github.sainm.dbtool.schema.SchemaManagerImpl;
import io.github.sainm.dbtool.schema.TableInfo;
import io.github.sainm.dbtool.schema.DdlGeneratorImpl;
import io.github.sainm.dbtool.transform.TypeConverter;
import io.github.sainm.dbtool.transform.TypeConverterImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

/**
 * Implementation of Migrator for cross-database migration.
 * Requirements: 9.1, 9.3, 9.4 - Direct database-to-database transfer with streaming
 */
public class MigratorImpl implements Migrator {

    private static final Logger logger = LoggerFactory.getLogger(MigratorImpl.class);

    private final TypeConverter typeConverter;

    public MigratorImpl() {
        this.typeConverter = new TypeConverterImpl();
    }

    @Override
    public MigrationResult migrateTable(String tableName, MigrationOptions options) {
        Objects.requireNonNull(tableName, "Table name cannot be null");
        Objects.requireNonNull(options, "Migration options cannot be null");
        Objects.requireNonNull(options.sourceConfig(), "Source config cannot be null");
        Objects.requireNonNull(options.targetConfig(), "Target config cannot be null");

        Instant startTime = Instant.now();
        logger.info("Starting migration of table: {}", tableName);

        try (DataSourceManagerImpl sourceDs = new DataSourceManagerImpl();
             DataSourceManagerImpl targetDs = new DataSourceManagerImpl()) {

            // Initialize connections
            sourceDs.createPooledDataSource(options.sourceConfig());
            targetDs.createPooledDataSource(options.targetConfig());

            // Migrate schema if requested
            if (options.includeSchema()) {
                migrateTableSchema(tableName, sourceDs, targetDs, options);
            }

            // Migrate data if requested
            long rowsMigrated = 0;
            if (options.includeData()) {
                rowsMigrated = migrateTableData(tableName, sourceDs, targetDs, options);
            }

            Duration duration = Duration.between(startTime, Instant.now());
            logger.info("Migration completed for table {}: {} rows in {}", tableName, rowsMigrated, duration);

            return MigrationResult.success(tableName, rowsMigrated, duration);

        } catch (Exception e) {
            Duration duration = Duration.between(startTime, Instant.now());
            logger.error("Migration failed for table {}: {}", tableName, e.getMessage(), e);
            return MigrationResult.failure(tableName, e.getMessage(), duration);
        }
    }

    @Override
    public List<MigrationResult> migrateTables(List<String> tableNames, MigrationOptions options) {
        Objects.requireNonNull(tableNames, "Table names cannot be null");
        Objects.requireNonNull(options, "Migration options cannot be null");

        if (tableNames.isEmpty()) {
            return Collections.emptyList();
        }

        logger.info("Starting parallel migration of {} tables", tableNames.size());

        ExecutorService executor = Executors.newFixedThreadPool(
            Math.min(options.parallelism(), tableNames.size())
        );

        try {
            List<Future<MigrationResult>> futures = new ArrayList<>();
            
            for (String tableName : tableNames) {
                futures.add(executor.submit(() -> migrateTable(tableName, options)));
            }

            List<MigrationResult> results = new ArrayList<>();
            for (Future<MigrationResult> future : futures) {
                try {
                    results.add(future.get());
                } catch (InterruptedException | ExecutionException e) {
                    logger.error("Migration task failed", e);
                    results.add(MigrationResult.failure("unknown", e.getMessage(), Duration.ZERO));
                }
            }

            return results;

        } finally {
            executor.shutdown();
            try {
                if (!executor.awaitTermination(60, TimeUnit.SECONDS)) {
                    executor.shutdownNow();
                }
            } catch (InterruptedException e) {
                executor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }

    @Override
    public MigrationResult migrateSchema(String schemaName, MigrationOptions options) {
        Objects.requireNonNull(schemaName, "Schema name cannot be null");
        Objects.requireNonNull(options, "Migration options cannot be null");

        Instant startTime = Instant.now();
        logger.info("Starting migration of schema: {}", schemaName);

        try (DataSourceManagerImpl sourceDs = new DataSourceManagerImpl()) {
            sourceDs.createPooledDataSource(options.sourceConfig());
            
            SchemaManagerImpl schemaManager = new SchemaManagerImpl(sourceDs);
            List<String> tables = schemaManager.listTables(schemaName);

            List<MigrationResult> results = migrateTables(tables, options);

            long totalRows = results.stream()
                .mapToLong(MigrationResult::rowsMigrated)
                .sum();
            
            boolean allSuccess = results.stream().allMatch(MigrationResult::success);
            Duration duration = Duration.between(startTime, Instant.now());

            if (allSuccess) {
                return MigrationResult.success(schemaName, totalRows, duration);
            } else {
                String errors = results.stream()
                    .filter(r -> !r.success())
                    .map(r -> r.tableName() + ": " + r.errorMessage())
                    .reduce((a, b) -> a + "; " + b)
                    .orElse("Unknown error");
                return MigrationResult.partial(schemaName, totalRows, errors, duration);
            }

        } catch (Exception e) {
            Duration duration = Duration.between(startTime, Instant.now());
            logger.error("Schema migration failed: {}", e.getMessage(), e);
            return MigrationResult.failure(schemaName, e.getMessage(), duration);
        }
    }

    private void migrateTableSchema(String tableName, DataSourceManager sourceDs, 
                                   DataSourceManager targetDs, MigrationOptions options) throws SQLException {
        logger.debug("Migrating schema for table: {}", tableName);

        SchemaManagerImpl sourceSchema = new SchemaManagerImpl(sourceDs);
        TableInfo sourceTableInfo = sourceSchema.getTableInfo(tableName);

        // Convert column types for target database
        List<TableInfo.ColumnInfo> convertedColumns = new ArrayList<>();
        for (TableInfo.ColumnInfo col : sourceTableInfo.columns()) {
            String sourceType = col.typeName();
            String targetType;
            
            // If source type already has size specification, don't add it again
            if (sourceType.contains("(")) {
                targetType = typeConverter.convertType(sourceType, sourceDs.getDatabaseType(), targetDs.getDatabaseType());
            } else {
                targetType = typeConverter.convertType(
                    sourceType, col.size(), col.decimalDigits(),
                    sourceDs.getDatabaseType(), targetDs.getDatabaseType()
                );
            }
            
            convertedColumns.add(new TableInfo.ColumnInfo(
                col.name(), targetType, 0, 0, // Size already in type string
                col.nullable(), col.defaultValue(), col.autoIncrement()
            ));
        }

        TableInfo targetTableInfo = new TableInfo(
            tableName, sourceTableInfo.schema(), convertedColumns,
            options.includeIndexes() ? sourceTableInfo.indexes() : Collections.emptyList(),
            sourceTableInfo.constraints(), sourceTableInfo.primaryKey()
        );

        // Generate and execute DDL on target
        DdlGeneratorImpl ddlGenerator = new DdlGeneratorImpl(targetDs.getDatabaseType());
        String ddl = ddlGenerator.generateCompleteDdl(targetTableInfo);

        try (Connection conn = targetDs.getConnection();
             Statement stmt = conn.createStatement()) {
            for (String sql : ddl.split(";")) {
                sql = sql.trim();
                if (!sql.isEmpty()) {
                    stmt.execute(sql);
                }
            }
        }

        logger.debug("Schema migrated for table: {}", tableName);
    }

    private long migrateTableData(String tableName, DataSourceManager sourceDs,
                                 DataSourceManager targetDs, MigrationOptions options) throws SQLException {
        logger.debug("Migrating data for table: {}", tableName);

        long rowsMigrated = 0;

        try (Connection sourceConn = sourceDs.getConnection();
             Connection targetConn = targetDs.getConnection()) {

            // Disable auto-commit for batch performance
            targetConn.setAutoCommit(false);

            // Stream data from source
            try (Statement sourceStmt = sourceConn.createStatement()) {
                sourceStmt.setFetchSize(options.batchSize());

                try (ResultSet rs = sourceStmt.executeQuery("SELECT * FROM \"" + tableName + "\"")) {
                    ResultSetMetaData metaData = rs.getMetaData();
                    int columnCount = metaData.getColumnCount();

                    // Build insert SQL
                    String insertSql = buildInsertSql(tableName, metaData);
                    
                    try (PreparedStatement insertStmt = targetConn.prepareStatement(insertSql)) {
                        int batchCount = 0;

                        while (rs.next()) {
                            for (int i = 1; i <= columnCount; i++) {
                                insertStmt.setObject(i, rs.getObject(i));
                            }
                            insertStmt.addBatch();
                            batchCount++;

                            if (batchCount >= options.batchSize()) {
                                int[] results = insertStmt.executeBatch();
                                rowsMigrated += countSuccessful(results);
                                batchCount = 0;
                            }
                        }

                        // Execute remaining batch
                        if (batchCount > 0) {
                            int[] results = insertStmt.executeBatch();
                            rowsMigrated += countSuccessful(results);
                        }

                        targetConn.commit();
                    }
                }
            }
        }

        logger.debug("Data migrated for table {}: {} rows", tableName, rowsMigrated);
        return rowsMigrated;
    }

    private String buildInsertSql(String tableName, ResultSetMetaData metaData) throws SQLException {
        int columnCount = metaData.getColumnCount();
        StringBuilder sql = new StringBuilder("INSERT INTO \"");
        sql.append(tableName).append("\" (");

        for (int i = 1; i <= columnCount; i++) {
            if (i > 1) sql.append(", ");
            sql.append("\"").append(metaData.getColumnName(i)).append("\"");
        }

        sql.append(") VALUES (");

        for (int i = 1; i <= columnCount; i++) {
            if (i > 1) sql.append(", ");
            sql.append("?");
        }

        sql.append(")");
        return sql.toString();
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

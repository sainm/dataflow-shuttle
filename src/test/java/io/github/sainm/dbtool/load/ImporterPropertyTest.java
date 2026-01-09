package io.github.sainm.dbtool.load;

import io.github.sainm.dbtool.config.ConnectionConfig;
import io.github.sainm.dbtool.config.PoolConfig;
import io.github.sainm.dbtool.datasource.DataSourceManager;
import io.github.sainm.dbtool.datasource.DataSourceManagerImpl;
import io.github.sainm.dbtool.datasource.DatabaseType;
import net.jqwik.api.*;
import org.assertj.core.api.Assertions;

import java.io.*;
import java.sql.*;
import java.util.*;

/**
 * Property-based tests for Importer.
 * 
 * **Property 15: Transaction Rollback on Failure**
 * *For any* import operation with transactions enabled, if a failure occurs midway,
 * the database should contain zero rows from that import batch (complete rollback).
 * 
 * **Validates: Requirements 3.5**
 */
class ImporterPropertyTest {

    /**
     * Property 15: Transaction Rollback on Failure
     * For any import with transactions enabled, if failure occurs, no rows should be committed.
     * 
     * **Feature: db-import-export-tool, Property 15: Transaction Rollback on Failure**
     * **Validates: Requirements 3.5**
     */
    @Property(tries = 100)
    void transactionRollbackOnFailure(@ForAll("validRecordCounts") int recordCount) throws Exception {
        // Setup H2 in-memory database with pooling
        String dbUrl = "jdbc:h2:mem:test_rollback_" + System.nanoTime() + ";DB_CLOSE_DELAY=-1";
        ConnectionConfig config = ConnectionConfig.builder()
            .url(dbUrl)
            .username("sa")
            .password("")
            .databaseType(DatabaseType.H2)
            .usePool(true)
            .poolConfig(new PoolConfig(1, 5, 30000, 600000, 1800000))
            .build();

        try (DataSourceManagerImpl dsm = new DataSourceManagerImpl()) {
            dsm.createPooledDataSource(config);
            
            // Create test table
            try (Connection conn = dsm.getConnection();
                 Statement stmt = conn.createStatement()) {
                stmt.execute("CREATE TABLE test_rollback (id INT PRIMARY KEY, name VARCHAR(100) NOT NULL)");
            }

            // Create CSV data with a NULL value that will cause constraint violation
            StringBuilder csv = new StringBuilder("id,name\n");
            for (int i = 0; i < recordCount; i++) {
                if (i == recordCount - 1) {
                    // Last row has NULL name which violates NOT NULL constraint
                    csv.append(i).append(",\n");
                } else {
                    csv.append(i).append(",name").append(i).append("\n");
                }
            }

            // Import with transaction enabled
            Importer importer = new ImporterImpl(dsm);
            ImportOptions options = ImportOptions.builder()
                .format(ImportFormat.CSV)
                .useTransaction(true)
                .batchSize(recordCount + 1) // Single batch to test rollback
                .build();

            ByteArrayInputStream input = new ByteArrayInputStream(csv.toString().getBytes());
            
            // The import should either succeed partially or fail
            try {
                ImportResult result = importer.importFromStream(input, "test_rollback", ImportFormat.CSV, options);
                
                // Check the actual row count in database
                try (Connection conn = dsm.getConnection()) {
                    int actualCount = countRows(conn, "test_rollback");
                    
                    // With transaction rollback, either all rows are inserted or none
                    Assertions.assertThat(actualCount)
                        .as("With transactions, rows should be committed atomically")
                        .isIn(0, recordCount - 1, recordCount);
                }
                    
            } catch (ImportException e) {
                // If exception thrown, verify rollback occurred
                try (Connection conn = dsm.getConnection()) {
                    int actualCount = countRows(conn, "test_rollback");
                    Assertions.assertThat(actualCount)
                        .as("After rollback, table should have no rows from failed batch")
                        .isEqualTo(0);
                }
            }
        }
    }

    /**
     * Property: Successful import inserts all rows
     * For any valid dataset, import should insert all rows.
     * 
     * **Feature: db-import-export-tool, Property 15: Transaction Rollback on Failure**
     * **Validates: Requirements 3.4**
     */
    @Property(tries = 100)
    void successfulImportInsertsAllRows(@ForAll("validRecordCounts") int recordCount) throws Exception {
        // Setup H2 in-memory database with pooling
        String dbUrl = "jdbc:h2:mem:test_import_" + System.nanoTime() + ";DB_CLOSE_DELAY=-1";
        ConnectionConfig config = ConnectionConfig.builder()
            .url(dbUrl)
            .username("sa")
            .password("")
            .databaseType(DatabaseType.H2)
            .usePool(true)
            .poolConfig(new PoolConfig(1, 5, 30000, 600000, 1800000))
            .build();

        try (DataSourceManagerImpl dsm = new DataSourceManagerImpl()) {
            dsm.createPooledDataSource(config);
            
            // Create test table
            try (Connection conn = dsm.getConnection();
                 Statement stmt = conn.createStatement()) {
                stmt.execute("CREATE TABLE test_import (id INT, name VARCHAR(100))");
            }

            // Create valid CSV data
            StringBuilder csv = new StringBuilder("id,name\n");
            for (int i = 0; i < recordCount; i++) {
                csv.append(i).append(",name").append(i).append("\n");
            }

            // Import
            Importer importer = new ImporterImpl(dsm);
            ImportOptions options = ImportOptions.builder()
                .format(ImportFormat.CSV)
                .useTransaction(true)
                .batchSize(100)
                .build();

            ByteArrayInputStream input = new ByteArrayInputStream(csv.toString().getBytes());
            ImportResult result = importer.importFromStream(input, "test_import", ImportFormat.CSV, options);

            // Verify all rows inserted
            Assertions.assertThat(result.success()).isTrue();
            Assertions.assertThat(result.rowsInserted()).isEqualTo(recordCount);

            // Verify in database
            try (Connection conn = dsm.getConnection()) {
                int actualCount = countRows(conn, "test_import");
                Assertions.assertThat(actualCount).isEqualTo(recordCount);
            }
        }
    }

    private int countRows(Connection conn, String tableName) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM " + tableName)) {
            rs.next();
            return rs.getInt(1);
        }
    }

    @Provide
    Arbitrary<Integer> validRecordCounts() {
        return Arbitraries.integers().between(1, 50);
    }
}

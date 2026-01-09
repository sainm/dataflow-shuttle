package io.github.sainm.dbtool.export;

import io.github.sainm.dbtool.config.ConnectionConfig;
import io.github.sainm.dbtool.config.PoolConfig;
import io.github.sainm.dbtool.datasource.DataSourceManager;
import io.github.sainm.dbtool.datasource.DataSourceManagerImpl;
import io.github.sainm.dbtool.datasource.DatabaseType;
import net.jqwik.api.*;
import net.jqwik.api.constraints.*;
import net.jqwik.api.lifecycle.*;

import java.io.*;
import java.nio.file.*;
import java.sql.*;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Property-based tests for incremental export functionality.
 * Feature: db-import-export-tool
 * 
 * Property 11: Incremental Export Filters by Timestamp
 * Validates: Requirements 10.2
 */
class IncrementalExportPropertyTest {
    
    private Path tempDir;
    
    private DataSourceManager createDataSourceManager() {
        ConnectionConfig config = new ConnectionConfig(
            "jdbc:h2:mem:incrementaltest" + System.nanoTime() + ";DB_CLOSE_DELAY=-1",
            "sa",
            "",
            "org.h2.Driver",
            DatabaseType.H2,
            false,
            new PoolConfig(1, 5, 30000, 600000, 1800000)
        );
        
        DataSourceManager dsm = new DataSourceManagerImpl();
        dsm.createPooledDataSource(config);
        return dsm;
    }
    
    @BeforeProperty
    void setUp() throws IOException {
        tempDir = Files.createTempDirectory("incremental-export-test");
    }
    
    @AfterProperty
    void tearDown() throws IOException {
        if (tempDir != null) {
            deleteDirectory(tempDir);
        }
    }
    
    /**
     * Property 11: Incremental Export Filters by Timestamp
     * For any table with a timestamp column and a given cutoff time,
     * incremental export should only include rows where the timestamp
     * is greater than the cutoff time.
     * 
     * Validates: Requirements 10.2
     */
    @Property(tries = 20)
    @Label("Property 11: Incremental Export Filters by Timestamp - Validates: Requirements 10.2")
    void incrementalExportFiltersCorrectly(
            @ForAll @IntRange(min = 5, max = 50) int totalRows,
            @ForAll @IntRange(min = 1, max = 10) int cutoffOffset) throws Exception {
        
        DataSourceManager dataSourceManager = createDataSourceManager();
        try {
            // Create table with timestamp column
            String tableName = "test_incremental_" + System.nanoTime();
            createTestTable(dataSourceManager, tableName);
            
            // Insert rows with varying timestamps - use hours to ensure clear separation
            LocalDateTime baseTime = LocalDateTime.of(2020, 1, 1, 0, 0, 0);
            List<LocalDateTime> timestamps = new ArrayList<>();
            
            for (int i = 0; i < totalRows; i++) {
                LocalDateTime ts = baseTime.plusHours(i);
                timestamps.add(ts);
                insertRow(dataSourceManager, tableName, i + 1, "data" + i, ts);
            }
            
            // Calculate cutoff time (somewhere in the middle)
            int cutoffIndex = Math.min(cutoffOffset, totalRows - 1);
            LocalDateTime cutoffTime = timestamps.get(cutoffIndex);
            
            // Count rows that should be exported (timestamp > cutoffTime)
            // Since we use strict > comparison, rows at cutoffIndex and before are excluded
            long expectedRows = totalRows - cutoffIndex - 1;
            
            // Perform incremental export
            Path outputPath = tempDir.resolve(tableName + ".csv");
            ExportOptions options = new ExportOptions(
                ExportFormat.CSV,
                outputPath,
                ",",
                false,
                false,
                null,
                null,
                null,
                null,
                null,
                1000
            );
            
            IncrementalExporter exporter = new IncrementalExporter(dataSourceManager);
            ExportResult result = exporter.exportIncremental(
                tableName, "created_at", cutoffTime, options);
            
            assertTrue(result.success(), "Export should succeed");
            assertEquals(expectedRows, result.rowCount(),
                "Should export only rows after cutoff time");
            
            // Verify exported data
            if (expectedRows > 0) {
                List<String> lines = Files.readAllLines(outputPath);
                // Account for header line in CSV
                assertTrue(lines.size() >= expectedRows,
                    "File should contain expected number of rows");
                
                // Verify all exported rows have timestamp > cutoff
                verifyExportedTimestamps(dataSourceManager, tableName, cutoffTime, result.rowCount());
            }
            
            // Cleanup
            dropTable(dataSourceManager, tableName);
        } finally {
            dataSourceManager.close();
        }
    }
    
    @Property(tries = 10)
    void incrementalExportWithNoMatchingRows(
            @ForAll @IntRange(min = 5, max = 20) int totalRows) throws Exception {
        
        DataSourceManager dataSourceManager = createDataSourceManager();
        try {
            String tableName = "test_no_match_" + System.nanoTime();
            createTestTable(dataSourceManager, tableName);
            
            // Insert rows with timestamps in the past
            LocalDateTime baseTime = LocalDateTime.now().minusDays(totalRows + 10);
            for (int i = 0; i < totalRows; i++) {
                LocalDateTime ts = baseTime.plusDays(i);
                insertRow(dataSourceManager, tableName, i + 1, "data" + i, ts);
            }
            
            // Use cutoff time after all rows
            LocalDateTime cutoffTime = LocalDateTime.now();
            
            Path outputPath = tempDir.resolve(tableName + ".csv");
            ExportOptions options = new ExportOptions(
                ExportFormat.CSV,
                outputPath,
                ",",
                false,
                false,
                null,
                null,
                null,
                null,
                null,
                1000
            );
            
            IncrementalExporter exporter = new IncrementalExporter(dataSourceManager);
            ExportResult result = exporter.exportIncremental(
                tableName, "created_at", cutoffTime, options);
            
            assertTrue(result.success(), "Export should succeed even with no matching rows");
            assertEquals(0, result.rowCount(), "Should export zero rows when cutoff is after all data");
            
            dropTable(dataSourceManager, tableName);
        } finally {
            dataSourceManager.close();
        }
    }
    
    @Property(tries = 10)
    void incrementalExportWithAllMatchingRows(
            @ForAll @IntRange(min = 5, max = 20) int totalRows) throws Exception {
        
        DataSourceManager dataSourceManager = createDataSourceManager();
        try {
            String tableName = "test_all_match_" + System.nanoTime();
            createTestTable(dataSourceManager, tableName);
            
            // Insert rows with timestamps in the future
            LocalDateTime baseTime = LocalDateTime.now().plusDays(1);
            for (int i = 0; i < totalRows; i++) {
                LocalDateTime ts = baseTime.plusDays(i);
                insertRow(dataSourceManager, tableName, i + 1, "data" + i, ts);
            }
            
            // Use cutoff time before all rows
            LocalDateTime cutoffTime = LocalDateTime.now();
            
            Path outputPath = tempDir.resolve(tableName + ".csv");
            ExportOptions options = new ExportOptions(
                ExportFormat.CSV,
                outputPath,
                ",",
                false,
                false,
                null,
                null,
                null,
                null,
                null,
                1000
            );
            
            IncrementalExporter exporter = new IncrementalExporter(dataSourceManager);
            ExportResult result = exporter.exportIncremental(
                tableName, "created_at", cutoffTime, options);
            
            assertTrue(result.success(), "Export should succeed");
            assertEquals(totalRows, result.rowCount(), 
                "Should export all rows when cutoff is before all data");
            
            dropTable(dataSourceManager, tableName);
        } finally {
            dataSourceManager.close();
        }
    }
    
    @Property(tries = 10)
    void checkpointSaveAndLoad(
            @ForAll @StringLength(min = 1, max = 50) @AlphaChars String tableName,
            @ForAll @LongRange(min = 0, max = 10000) long processedRows,
            @ForAll @LongRange(min = 0, max = 10000) long totalRows) throws Exception {
        
        Path checkpointDir = tempDir.resolve("checkpoints");
        CheckpointManager manager = new CheckpointManager(checkpointDir);
        
        String operationId = "test_op_" + System.nanoTime();
        Path outputPath = tempDir.resolve("output.csv");
        
        CheckpointManager.Checkpoint original = new CheckpointManager.Checkpoint(
            operationId,
            tableName,
            processedRows,
            totalRows,
            "last_id_123",
            outputPath,
            LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS),
            CheckpointManager.CheckpointStatus.IN_PROGRESS,
            null
        );
        
        // Save checkpoint
        manager.saveCheckpoint(operationId, original);
        
        // Verify checkpoint exists
        assertTrue(manager.hasCheckpoint(operationId));
        
        // Load checkpoint
        CheckpointManager.Checkpoint loaded = manager.loadCheckpoint(operationId);
        
        assertNotNull(loaded);
        assertEquals(original.operationId(), loaded.operationId());
        assertEquals(original.tableName(), loaded.tableName());
        assertEquals(original.processedRows(), loaded.processedRows());
        assertEquals(original.totalRows(), loaded.totalRows());
        assertEquals(original.lastProcessedId(), loaded.lastProcessedId());
        assertEquals(original.status(), loaded.status());
        
        // Delete checkpoint
        manager.deleteCheckpoint(operationId);
        assertFalse(manager.hasCheckpoint(operationId));
    }
    
    @Property(tries = 10)
    void checkpointStatusTransitions(
            @ForAll("checkpointStatuses") CheckpointManager.CheckpointStatus status) 
            throws Exception {
        
        Path checkpointDir = tempDir.resolve("checkpoints_status");
        CheckpointManager manager = new CheckpointManager(checkpointDir);
        
        String operationId = "status_test_" + System.nanoTime();
        
        CheckpointManager.Checkpoint checkpoint = new CheckpointManager.Checkpoint(
            operationId,
            "test_table",
            100,
            1000,
            "id_100",
            tempDir.resolve("output.csv"),
            LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS),
            status,
            null
        );
        
        manager.saveCheckpoint(operationId, checkpoint);
        CheckpointManager.Checkpoint loaded = manager.loadCheckpoint(operationId);
        
        assertEquals(status, loaded.status());
        
        // Verify canResume logic
        boolean expectedCanResume = (status == CheckpointManager.CheckpointStatus.IN_PROGRESS 
            || status == CheckpointManager.CheckpointStatus.PAUSED);
        assertEquals(expectedCanResume, loaded.canResume());
        
        // Verify isComplete logic
        boolean expectedComplete = (status == CheckpointManager.CheckpointStatus.COMPLETED);
        assertEquals(expectedComplete, loaded.isComplete());
    }
    
    @Provide
    Arbitrary<CheckpointManager.CheckpointStatus> checkpointStatuses() {
        return Arbitraries.of(CheckpointManager.CheckpointStatus.values());
    }
    
    /**
     * Property test for ExportMetadata save/load round trip.
     * Validates: Requirements 10.3 - Export metadata storage
     */
    @Property(tries = 10)
    @Label("ExportMetadata Round Trip - Validates: Requirements 10.3")
    void exportMetadataSaveAndLoad(
            @ForAll @StringLength(min = 1, max = 30) @AlphaChars String tableName,
            @ForAll @LongRange(min = 0, max = 100000) long rowCount) throws Exception {
        
        Path metadataPath = tempDir.resolve("export-metadata.properties");
        LocalDateTime exportTime = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        String checksum = "abc123def456";
        String outputFile = "/path/to/output.csv";
        
        ExportMetadata original = ExportMetadata.builder()
            .tableName(tableName)
            .timestampColumn("created_at")
            .lastExportTime(exportTime)
            .rowCount(rowCount)
            .checksum(checksum)
            .outputFile(outputFile)
            .build();
        
        // Save metadata
        original.save(metadataPath);
        
        // Verify metadata exists
        assertTrue(ExportMetadata.exists(metadataPath, tableName));
        
        // Load metadata
        ExportMetadata loaded = ExportMetadata.load(metadataPath, tableName);
        
        assertNotNull(loaded);
        assertEquals(original.tableName(), loaded.tableName());
        assertEquals(original.timestampColumn(), loaded.timestampColumn());
        assertEquals(original.lastExportTime(), loaded.lastExportTime());
        assertEquals(original.rowCount(), loaded.rowCount());
        assertEquals(original.checksum(), loaded.checksum());
        assertEquals(original.outputFile(), loaded.outputFile());
        
        // Delete metadata
        ExportMetadata.delete(metadataPath, tableName);
        assertFalse(ExportMetadata.exists(metadataPath, tableName));
    }
    
    /**
     * Property test for ProgressState save/load round trip.
     * Validates: Requirements 10.1 - Progress saving for resumption
     */
    @Property(tries = 10)
    @Label("ProgressState Round Trip - Validates: Requirements 10.1")
    void progressStateSaveAndLoad(
            @ForAll @StringLength(min = 1, max = 30) @AlphaChars String tableName,
            @ForAll @LongRange(min = 0, max = 10000) long processedRows,
            @ForAll @LongRange(min = 0, max = 10000) long totalRows,
            @ForAll("progressStatuses") ProgressState.OperationStatus status) throws Exception {
        
        Path progressDir = tempDir.resolve("progress");
        String operationId = "test_progress_" + System.nanoTime();
        Path outputPath = tempDir.resolve("output.csv");
        LocalDateTime startTime = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        
        ProgressState original = new ProgressState(
            operationId,
            tableName,
            "export",
            processedRows,
            totalRows,
            "last_key_123",
            "id",
            outputPath,
            startTime,
            startTime,
            status,
            status == ProgressState.OperationStatus.FAILED ? "Test error" : null
        );
        
        // Save progress state
        original.save(progressDir);
        
        // Verify progress state exists
        assertTrue(ProgressState.exists(progressDir, operationId));
        
        // Load progress state
        ProgressState loaded = ProgressState.load(progressDir, operationId);
        
        assertNotNull(loaded);
        assertEquals(original.operationId(), loaded.operationId());
        assertEquals(original.tableName(), loaded.tableName());
        assertEquals(original.operationType(), loaded.operationType());
        assertEquals(original.processedRows(), loaded.processedRows());
        assertEquals(original.totalRows(), loaded.totalRows());
        assertEquals(original.lastProcessedKey(), loaded.lastProcessedKey());
        assertEquals(original.primaryKeyColumn(), loaded.primaryKeyColumn());
        assertEquals(original.status(), loaded.status());
        
        // Verify canResume logic
        boolean expectedCanResume = (status == ProgressState.OperationStatus.IN_PROGRESS 
            || status == ProgressState.OperationStatus.PAUSED);
        assertEquals(expectedCanResume, loaded.canResume());
        
        // Verify isComplete logic
        assertEquals(status == ProgressState.OperationStatus.COMPLETED, loaded.isComplete());
        
        // Verify hasFailed logic
        assertEquals(status == ProgressState.OperationStatus.FAILED, loaded.hasFailed());
        
        // Delete progress state
        ProgressState.delete(progressDir, operationId);
        assertFalse(ProgressState.exists(progressDir, operationId));
    }
    
    @Provide
    Arbitrary<ProgressState.OperationStatus> progressStatuses() {
        return Arbitraries.of(ProgressState.OperationStatus.values());
    }
    
    private void createTestTable(DataSourceManager dataSourceManager, String tableName) throws SQLException {
        try (Connection conn = dataSourceManager.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE TABLE " + tableName + " (" +
                "id INT PRIMARY KEY, " +
                "data VARCHAR(255), " +
                "created_at TIMESTAMP)");
        }
    }
    
    private void insertRow(DataSourceManager dataSourceManager, String tableName, int id, String data, LocalDateTime timestamp) 
            throws SQLException {
        String sql = "INSERT INTO " + tableName + " (id, data, created_at) VALUES (?, ?, ?)";
        try (Connection conn = dataSourceManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, id);
            stmt.setString(2, data);
            stmt.setTimestamp(3, Timestamp.valueOf(timestamp));
            stmt.executeUpdate();
        }
    }
    
    private void verifyExportedTimestamps(DataSourceManager dataSourceManager, String tableName, LocalDateTime cutoff, long expectedCount) 
            throws SQLException {
        String sql = "SELECT COUNT(*) FROM " + tableName + " WHERE created_at > ?";
        try (Connection conn = dataSourceManager.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setTimestamp(1, Timestamp.valueOf(cutoff));
            try (ResultSet rs = stmt.executeQuery()) {
                assertTrue(rs.next());
                assertEquals(expectedCount, rs.getLong(1));
            }
        }
    }
    
    private void dropTable(DataSourceManager dataSourceManager, String tableName) throws SQLException {
        try (Connection conn = dataSourceManager.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute("DROP TABLE IF EXISTS " + tableName);
        }
    }
    
    private void deleteDirectory(Path dir) throws IOException {
        if (Files.exists(dir)) {
            Files.walk(dir)
                .sorted(Comparator.reverseOrder())
                .forEach(path -> {
                    try {
                        Files.delete(path);
                    } catch (IOException e) {
                        // Ignore
                    }
                });
        }
    }
}

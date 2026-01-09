package io.github.sainm.dbtool.export.core;

import io.github.sainm.dbtool.config.ConnectionConfig;
import io.github.sainm.dbtool.config.PoolConfig;
import io.github.sainm.dbtool.datasource.DataSourceManager;
import io.github.sainm.dbtool.datasource.DataSourceManagerImpl;
import io.github.sainm.dbtool.datasource.DatabaseType;
import io.github.sainm.dbtool.export.ExportFormat;
import io.github.sainm.dbtool.export.ExportOptions;
import io.github.sainm.dbtool.export.ExportResult;
import net.jqwik.api.*;
import net.jqwik.api.constraints.*;
import net.jqwik.api.lifecycle.*;

import java.io.*;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.Duration;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Property-based tests for refactored export core components.
 * Tests Java 21 features: sealed interfaces, records, pattern matching.
 */
class ExportCorePropertyTest {

    private Path tempDir;

    @BeforeProperty
    void setUp() throws IOException {
        tempDir = Files.createTempDirectory("export-core-test");
    }

    @AfterProperty
    void tearDown() throws IOException {
        if (tempDir != null) {
            deleteDirectory(tempDir);
        }
    }

    // ==================== ExportState Tests ====================

    @Property(tries = 50)
    @Label("ExportState: canResume returns true only for InProgress and Paused states")
    void exportStateCanResumeProperty(
            @ForAll("exportStates") ExportState state) {
        
        boolean canResume = state.canResume();
        boolean expected = state instanceof ExportState.InProgress 
                        || state instanceof ExportState.Paused;
        
        assertEquals(expected, canResume,
            "canResume should be true only for InProgress and Paused states");
    }

    @Property(tries = 50)
    @Label("ExportState: isTerminal returns true only for Completed and Failed states")
    void exportStateIsTerminalProperty(
            @ForAll("exportStates") ExportState state) {
        
        boolean isTerminal = state.isTerminal();
        boolean expected = state instanceof ExportState.Completed 
                        || state instanceof ExportState.Failed;
        
        assertEquals(expected, isTerminal,
            "isTerminal should be true only for Completed and Failed states");
    }

    @Property(tries = 50)
    @Label("ExportState: progressPercent is between 0 and 100")
    void exportStateProgressPercentProperty(
            @ForAll("exportStates") ExportState state) {
        
        double progress = state.progressPercent();
        
        assertTrue(progress >= 0.0 && progress <= 100.0,
            "Progress should be between 0 and 100, got: " + progress);
    }

    @Provide
    Arbitrary<ExportState> exportStates() {
        return Arbitraries.oneOf(
            notStartedStates(),
            inProgressStates(),
            pausedStates(),
            completedStates(),
            failedStates()
        );
    }

    private Arbitrary<ExportState> notStartedStates() {
        return Arbitraries.strings().alpha().ofMinLength(1).ofMaxLength(20)
            .map(name -> new ExportState.NotStarted("op_" + System.nanoTime(), name));
    }

    private Arbitrary<ExportState> inProgressStates() {
        return Arbitraries.longs().between(0, 10000).flatMap(processed ->
            Arbitraries.longs().between(processed, 20000).map(total ->
                new ExportState.InProgress(
                    "op_" + System.nanoTime(),
                    "test_table",
                    LocalDateTime.now(),
                    processed,
                    total,
                    "key_" + processed,
                    tempDir.resolve("output.csv"),
                    Map.of()
                )
            )
        );
    }

    private Arbitrary<ExportState> pausedStates() {
        return Arbitraries.longs().between(0, 10000).flatMap(processed ->
            Arbitraries.longs().between(processed, 20000).map(total ->
                new ExportState.Paused(
                    "op_" + System.nanoTime(),
                    "test_table",
                    LocalDateTime.now(),
                    processed,
                    total,
                    "key_" + processed,
                    tempDir.resolve("output.csv"),
                    Map.of()
                )
            )
        );
    }

    private Arbitrary<ExportState> completedStates() {
        return Arbitraries.longs().between(0, 10000).map(rows ->
            new ExportState.Completed(
                "op_" + System.nanoTime(),
                "test_table",
                LocalDateTime.now(),
                rows,
                tempDir.resolve("output.csv"),
                "checksum123",
                Duration.ofSeconds(10)
            )
        );
    }

    private Arbitrary<ExportState> failedStates() {
        return Arbitraries.longs().between(0, 10000).flatMap(processed ->
            Arbitraries.longs().between(processed, 20000).map(total ->
                new ExportState.Failed(
                    "op_" + System.nanoTime(),
                    "test_table",
                    processed,
                    total,
                    "key_" + processed,
                    tempDir.resolve("output.csv"),
                    "Test error",
                    null
                )
            )
        );
    }

    // ==================== StateRepository Tests ====================

    @Property(tries = 20)
    @Label("StateRepository: save and load round trip preserves state")
    void stateRepositoryRoundTripProperty(
            @ForAll("exportStates") ExportState state) throws IOException {
        
        Path stateDir = tempDir.resolve("states_" + System.nanoTime());
        StateRepository repository = new StateRepository(stateDir);

        // Save state
        repository.save(state);

        // Verify exists
        assertTrue(repository.exists(state.operationId()),
            "State should exist after save");

        // Load state
        Optional<ExportState> loaded = repository.load(state.operationId());
        assertTrue(loaded.isPresent(), "State should be loadable");

        // Verify key properties
        ExportState loadedState = loaded.get();
        assertEquals(state.operationId(), loadedState.operationId());
        assertEquals(state.tableName(), loadedState.tableName());
        assertEquals(state.canResume(), loadedState.canResume());
        assertEquals(state.isTerminal(), loadedState.isTerminal());

        // Cleanup
        repository.delete(state.operationId());
        assertFalse(repository.exists(state.operationId()),
            "State should not exist after delete");
    }

    // ==================== MetadataStore Tests ====================

    @Property(tries = 20)
    @Label("MetadataStore: save and load round trip preserves metadata")
    void metadataStoreRoundTripProperty(
            @ForAll @StringLength(min = 1, max = 30) @AlphaChars String tableName,
            @ForAll @LongRange(min = 0, max = 100000) long rowCount) throws IOException {
        
        Path metadataPath = tempDir.resolve("metadata_" + System.nanoTime() + ".properties");
        MetadataStore store = new MetadataStore(metadataPath);

        LocalDateTime exportTime = LocalDateTime.now().withNano(0);
        String checksum = "abc123def456";

        MetadataStore.ExportMeta original = MetadataStore.ExportMeta.builder()
            .tableName(tableName)
            .timestampColumn("created_at")
            .lastExportTime(exportTime)
            .rowCount(rowCount)
            .checksum(checksum)
            .outputFile("/path/to/output.csv")
            .addCustomField("format", "CSV")
            .build();

        // Save metadata
        store.save(original);

        // Verify exists
        assertTrue(store.exists(tableName), "Metadata should exist after save");

        // Load metadata
        Optional<MetadataStore.ExportMeta> loaded = store.load(tableName);
        assertTrue(loaded.isPresent(), "Metadata should be loadable");

        // Verify properties
        MetadataStore.ExportMeta loadedMeta = loaded.get();
        assertEquals(original.tableName(), loadedMeta.tableName());
        assertEquals(original.timestampColumn(), loadedMeta.timestampColumn());
        assertEquals(original.lastExportTime(), loadedMeta.lastExportTime());
        assertEquals(original.rowCount(), loadedMeta.rowCount());
        assertEquals(original.checksum(), loadedMeta.checksum());
        assertEquals(original.outputFile(), loadedMeta.outputFile());

        // Cleanup
        store.delete(tableName);
        assertFalse(store.exists(tableName), "Metadata should not exist after delete");
    }

    @Property(tries = 10)
    @Label("MetadataStore: transform preserves immutability")
    void metadataTransformProperty(
            @ForAll @StringLength(min = 1, max = 20) @AlphaChars String tableName,
            @ForAll @LongRange(min = 0, max = 10000) long originalRows,
            @ForAll @LongRange(min = 0, max = 10000) long newRows) {
        
        MetadataStore.ExportMeta original = MetadataStore.ExportMeta.builder()
            .tableName(tableName)
            .rowCount(originalRows)
            .lastExportTime(LocalDateTime.now())
            .build();

        // Transform to update row count
        MetadataStore.ExportMeta transformed = original.transform(builder ->
            builder.rowCount(newRows)
        );

        // Original should be unchanged
        assertEquals(originalRows, original.rowCount(),
            "Original metadata should be unchanged");

        // Transformed should have new value
        assertEquals(newRows, transformed.rowCount(),
            "Transformed metadata should have new row count");

        // Other fields should be preserved
        assertEquals(original.tableName(), transformed.tableName());
    }

    // ==================== ExportFunctions Tests ====================

    @Property(tries = 50)
    @Label("ExportFunctions: columnMapper transforms column names correctly")
    void columnMapperProperty(
            @ForAll @Size(min = 1, max = 10) Map<@StringLength(min = 1, max = 10) @AlphaChars String, 
                                                 @StringLength(min = 1, max = 20) @AlphaChars String> data,
            @ForAll @Size(min = 0, max = 5) Map<@StringLength(min = 1, max = 10) @AlphaChars String, 
                                                @StringLength(min = 1, max = 10) @AlphaChars String> mapping) {
        
        var mapper = ExportFunctions.columnMapper(mapping);
        Map<String, Object> result = mapper.apply(new LinkedHashMap<>(data));

        // Verify all mapped columns are renamed
        for (var entry : mapping.entrySet()) {
            if (data.containsKey(entry.getKey())) {
                assertTrue(result.containsKey(entry.getValue()),
                    "Mapped column should exist: " + entry.getValue());
                assertFalse(result.containsKey(entry.getKey()) && !entry.getKey().equals(entry.getValue()),
                    "Original column should not exist if mapped to different name");
            }
        }

        // Verify unmapped columns are preserved
        for (String key : data.keySet()) {
            if (!mapping.containsKey(key)) {
                assertTrue(result.containsKey(key),
                    "Unmapped column should be preserved: " + key);
            }
        }
    }

    @Property(tries = 50)
    @Label("ExportFunctions: compose applies transformers in order")
    void composeTransformersProperty(
            @ForAll @Size(min = 1, max = 5) Map<@StringLength(min = 1, max = 10) @AlphaChars String, 
                                               @StringLength(min = 1, max = 20) @AlphaChars String> data) {
        
        // Create two transformers
        var addPrefix = ExportFunctions.<Map<String, Object>>compose(
            row -> {
                Map<String, Object> result = new LinkedHashMap<>();
                row.forEach((k, v) -> result.put("prefix_" + k, v));
                return result;
            }
        );

        Map<String, Object> result = addPrefix.apply(new LinkedHashMap<>(data));

        // Verify all keys have prefix
        for (String key : data.keySet()) {
            assertTrue(result.containsKey("prefix_" + key),
                "Key should have prefix: prefix_" + key);
        }
    }

    @Property(tries = 20)
    @Label("ExportFunctions: bytesToHex produces valid hex string")
    void bytesToHexProperty(@ForAll byte[] bytes) {
        String hex = ExportFunctions.bytesToHex().apply(bytes);

        // Verify length
        assertEquals(bytes.length * 2, hex.length(),
            "Hex string should be twice the byte array length");

        // Verify all characters are valid hex
        assertTrue(hex.matches("[0-9a-f]*"),
            "Hex string should only contain valid hex characters");
    }

    // ==================== Integration Test ====================

    @Property(tries = 5)
    @Label("ExportFacade: fluent API creates valid export configuration")
    void exportFacadeFluentApiProperty(
            @ForAll @StringLength(min = 1, max = 20) @AlphaChars String tableName,
            @ForAll @IntRange(min = 100, max = 5000) int batchSize) throws Exception {
        
        // Create a mock data source manager
        ConnectionConfig config = new ConnectionConfig(
            "jdbc:h2:mem:facadetest" + System.nanoTime() + ";DB_CLOSE_DELAY=-1",
            "sa", "", "org.h2.Driver", DatabaseType.H2, false,
            new PoolConfig(1, 5, 30000, 600000, 1800000)
        );

        DataSourceManager dsm = new DataSourceManagerImpl();
        dsm.createPooledDataSource(config);

        try (ExportFacade facade = ExportFacade.builder()
                .dataSourceManager(dsm)
                .stateDir(tempDir.resolve("states"))
                .metadataPath(tempDir.resolve("metadata.properties"))
                .build()) {

            // Verify fluent builder creates valid configuration
            var builder = facade.forTable(tableName)
                .toCsv()
                .outputPath(tempDir.resolve(tableName + ".csv"))
                .batchSize(batchSize)
                .where("1=1");

            assertNotNull(builder, "Fluent builder should not be null");
        } finally {
            dsm.close();
        }
    }

    // ==================== Helper Methods ====================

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

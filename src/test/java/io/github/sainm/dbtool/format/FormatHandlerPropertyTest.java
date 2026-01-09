package io.github.sainm.dbtool.format;

import net.jqwik.api.*;
import net.jqwik.api.constraints.*;
import org.assertj.core.api.Assertions;

import java.io.*;
import java.util.*;

/**
 * Property-based tests for format handlers.
 * 
 * **Property 1: Export-Import Round Trip (Data Integrity)**
 * *For any* valid dataset and export format (CSV, JSON, SQL), exporting the data 
 * and then importing it back should produce an equivalent dataset with the same 
 * row count and column values.
 * 
 * **Validates: Requirements 2.3, 2.4, 2.5, 3.1, 3.2, 3.3**
 */
class FormatHandlerPropertyTest {

    /**
     * Property 1: CSV Round Trip
     * For any valid dataset, writing to CSV and reading back should produce equivalent data.
     * 
     * **Feature: db-import-export-tool, Property 1: Export-Import Round Trip**
     * **Validates: Requirements 2.3, 3.1**
     */
    @Property(tries = 100)
    void csvRoundTrip(@ForAll("validRecords") List<Map<String, Object>> records) {
        if (records.isEmpty()) {
            return; // Skip empty datasets
        }

        CsvHandler handler = new CsvHandler();
        
        // Write to bytes
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        handler.write(records, out);
        
        // Read back
        ByteArrayInputStream in = new ByteArrayInputStream(out.toByteArray());
        List<Map<String, Object>> result = handler.read(in);
        
        // Verify row count
        Assertions.assertThat(result).hasSize(records.size());
        
        // Verify data (CSV converts everything to strings)
        for (int i = 0; i < records.size(); i++) {
            Map<String, Object> original = records.get(i);
            Map<String, Object> restored = result.get(i);
            
            Assertions.assertThat(restored.keySet()).containsExactlyInAnyOrderElementsOf(original.keySet());
            
            for (String key : original.keySet()) {
                String originalValue = original.get(key) != null ? original.get(key).toString() : "";
                String restoredValue = restored.get(key) != null ? restored.get(key).toString() : "";
                Assertions.assertThat(restoredValue).isEqualTo(originalValue);
            }
        }
    }

    /**
     * Property 1: JSON Round Trip
     * For any valid dataset, writing to JSON and reading back should produce equivalent data.
     * 
     * **Feature: db-import-export-tool, Property 1: Export-Import Round Trip**
     * **Validates: Requirements 2.4, 3.2**
     */
    @Property(tries = 100)
    void jsonRoundTrip(@ForAll("validRecords") List<Map<String, Object>> records) {
        if (records.isEmpty()) {
            return; // Skip empty datasets
        }

        JsonHandler handler = new JsonHandler();
        
        // Write to bytes
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        handler.write(records, out);
        
        // Read back
        ByteArrayInputStream in = new ByteArrayInputStream(out.toByteArray());
        List<Map<String, Object>> result = handler.read(in);
        
        // Verify row count
        Assertions.assertThat(result).hasSize(records.size());
        
        // Verify data
        for (int i = 0; i < records.size(); i++) {
            Map<String, Object> original = records.get(i);
            Map<String, Object> restored = result.get(i);
            
            Assertions.assertThat(restored.keySet()).containsExactlyInAnyOrderElementsOf(original.keySet());
            
            for (String key : original.keySet()) {
                Object originalValue = original.get(key);
                Object restoredValue = restored.get(key);
                
                // JSON may convert integers to different numeric types
                if (originalValue instanceof Number && restoredValue instanceof Number) {
                    Assertions.assertThat(((Number) restoredValue).doubleValue())
                        .isEqualTo(((Number) originalValue).doubleValue());
                } else {
                    Assertions.assertThat(restoredValue).isEqualTo(originalValue);
                }
            }
        }
    }

    /**
     * Property 1: SQL Round Trip
     * For any valid dataset, writing to SQL INSERT statements and parsing back 
     * should produce equivalent data.
     * 
     * **Feature: db-import-export-tool, Property 1: Export-Import Round Trip**
     * **Validates: Requirements 2.5, 3.3**
     */
    @Property(tries = 100)
    void sqlRoundTrip(@ForAll("validRecordsForSql") List<Map<String, Object>> records) {
        if (records.isEmpty()) {
            return; // Skip empty datasets
        }

        SqlHandler handler = new SqlHandler("test_table");
        
        // Write to bytes
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        handler.write(records, out);
        
        // Read back
        ByteArrayInputStream in = new ByteArrayInputStream(out.toByteArray());
        List<Map<String, Object>> result = handler.read(in);
        
        // Verify row count
        Assertions.assertThat(result).hasSize(records.size());
        
        // Verify data
        for (int i = 0; i < records.size(); i++) {
            Map<String, Object> original = records.get(i);
            Map<String, Object> restored = result.get(i);
            
            Assertions.assertThat(restored.keySet()).containsExactlyInAnyOrderElementsOf(original.keySet());
            
            for (String key : original.keySet()) {
                Object originalValue = original.get(key);
                Object restoredValue = restored.get(key);
                
                // SQL parsing converts values - compare string representations
                String originalStr = originalValue != null ? originalValue.toString() : null;
                String restoredStr = restoredValue != null ? restoredValue.toString() : null;
                
                if (originalValue == null) {
                    Assertions.assertThat(restoredValue).isNull();
                } else if (originalValue instanceof Number && restoredValue instanceof Number) {
                    Assertions.assertThat(((Number) restoredValue).doubleValue())
                        .isCloseTo(((Number) originalValue).doubleValue(), Assertions.within(0.0001));
                } else if (originalValue instanceof Boolean) {
                    Assertions.assertThat(restoredValue).isEqualTo(originalValue);
                } else {
                    Assertions.assertThat(restoredStr).isEqualTo(originalStr);
                }
            }
        }
    }

    /**
     * Property: CSV streaming produces same result as batch
     * 
     * **Feature: db-import-export-tool, Property 1: Export-Import Round Trip**
     * **Validates: Requirements 2.6**
     */
    @Property(tries = 100)
    void csvStreamingEquivalentToBatch(@ForAll("validRecords") List<Map<String, Object>> records) {
        if (records.isEmpty()) {
            return;
        }

        CsvHandler handler = new CsvHandler();
        
        // Batch write
        ByteArrayOutputStream batchOut = new ByteArrayOutputStream();
        handler.write(records, batchOut);
        
        // Streaming write
        ByteArrayOutputStream streamOut = new ByteArrayOutputStream();
        handler.writeStreaming(records.iterator(), streamOut);
        
        // Results should be identical
        Assertions.assertThat(streamOut.toByteArray()).isEqualTo(batchOut.toByteArray());
    }

    /**
     * Property: JSON streaming produces same result as batch
     * 
     * **Feature: db-import-export-tool, Property 1: Export-Import Round Trip**
     * **Validates: Requirements 2.6**
     */
    @Property(tries = 100)
    void jsonStreamingEquivalentToBatch(@ForAll("validRecords") List<Map<String, Object>> records) {
        if (records.isEmpty()) {
            return;
        }

        JsonHandler handler = new JsonHandler();
        
        // Batch write
        ByteArrayOutputStream batchOut = new ByteArrayOutputStream();
        handler.write(records, batchOut);
        
        // Streaming write
        ByteArrayOutputStream streamOut = new ByteArrayOutputStream();
        handler.writeStreaming(records.iterator(), streamOut);
        
        // Results should be identical
        Assertions.assertThat(streamOut.toByteArray()).isEqualTo(batchOut.toByteArray());
    }

    /**
     * Provides valid records for testing.
     * Generates records with simple string and numeric values.
     */
    @Provide
    Arbitrary<List<Map<String, Object>>> validRecords() {
        Arbitrary<String> columnNames = Arbitraries.strings()
            .alpha()
            .ofMinLength(1)
            .ofMaxLength(20);
        
        Arbitrary<Object> values = Arbitraries.oneOf(
            Arbitraries.strings().ofMinLength(0).ofMaxLength(50)
                .filter(s -> !s.contains("\n") && !s.contains("\r")), // Avoid newlines in CSV
            Arbitraries.integers().between(-1000000, 1000000),
            Arbitraries.doubles().between(-1000000.0, 1000000.0),
            Arbitraries.of(true, false)
        );
        
        Arbitrary<Map<String, Object>> record = Arbitraries.maps(columnNames, values)
            .ofMinSize(1)
            .ofMaxSize(10);
        
        return record.list().ofMinSize(1).ofMaxSize(50)
            .filter(list -> {
                // Ensure all records have the same keys
                if (list.isEmpty()) return true;
                Set<String> firstKeys = list.get(0).keySet();
                return list.stream().allMatch(r -> r.keySet().equals(firstKeys));
            });
    }

    /**
     * Provides valid records for SQL testing.
     * SQL has stricter requirements on column names.
     */
    @Provide
    Arbitrary<List<Map<String, Object>>> validRecordsForSql() {
        // Use simple alphanumeric column names
        Arbitrary<String> columnNames = Arbitraries.strings()
            .withCharRange('a', 'z')
            .ofMinLength(2)
            .ofMaxLength(10);
        
        // Use simple values that won't cause parsing issues
        Arbitrary<Object> values = Arbitraries.oneOf(
            Arbitraries.strings()
                .withCharRange('a', 'z')
                .ofMinLength(1)
                .ofMaxLength(20),
            Arbitraries.integers().between(0, 10000),
            Arbitraries.of(true, false)
        );
        
        // Create records with consistent keys
        return columnNames.list().ofSize(3).uniqueElements().flatMap(keys -> {
            Arbitrary<Map<String, Object>> record = Arbitraries.just(keys).flatMap(k -> {
                return values.list().ofSize(k.size()).map(vals -> {
                    Map<String, Object> map = new LinkedHashMap<>();
                    for (int i = 0; i < k.size(); i++) {
                        map.put(k.get(i), vals.get(i));
                    }
                    return map;
                });
            });
            return record.list().ofMinSize(1).ofMaxSize(10);
        });
    }
}

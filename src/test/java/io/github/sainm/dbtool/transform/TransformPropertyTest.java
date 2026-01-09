package io.github.sainm.dbtool.transform;

import net.jqwik.api.*;
import org.assertj.core.api.Assertions;

import java.util.*;

/**
 * Property-based tests for transform components.
 */
class TransformPropertyTest {

    private final DataFilter dataFilter = new DataFilterImpl();
    private final ColumnMapper columnMapper = new ColumnMapperImpl();
    private final DataMasker dataMasker = new DataMaskerImpl();

    /**
     * Property 4: WHERE Filtering Produces Correct Subset
     * For any table with data and any valid WHERE clause, the exported data should 
     * contain exactly the rows that match the WHERE condition and no others.
     * 
     * **Feature: db-import-export-tool, Property 4: WHERE Filtering Produces Correct Subset**
     * **Validates: Requirements 8.1**
     */
    @Property(tries = 100)
    void whereFilteringProducesCorrectSubset(
            @ForAll("recordsWithNumericId") List<Map<String, Object>> records,
            @ForAll("filterThresholds") int threshold) {
        
        if (records.isEmpty()) return;

        // Create filter: id > threshold
        FilterCriteria criteria = FilterCriteria.builder()
            .greaterThan("id", threshold)
            .build();

        // Filter records
        List<Map<String, Object>> filtered = dataFilter.filter(records, criteria);

        // Verify: all filtered records match the condition
        for (Map<String, Object> record : filtered) {
            int id = ((Number) record.get("id")).intValue();
            Assertions.assertThat(id)
                .as("Filtered record should match WHERE condition")
                .isGreaterThan(threshold);
        }

        // Verify: no matching records were excluded
        long expectedCount = records.stream()
            .filter(r -> ((Number) r.get("id")).intValue() > threshold)
            .count();
        Assertions.assertThat(filtered).hasSize((int) expectedCount);
    }

    /**
     * Property 5: Column Mapping Transforms Output Correctly
     * For any column mapping configuration, the exported/imported data should use 
     * the mapped column names, and the original column names should not appear.
     * 
     * **Feature: db-import-export-tool, Property 5: Column Mapping Transforms Output Correctly**
     * **Validates: Requirements 8.2**
     */
    @Property(tries = 100)
    void columnMappingTransformsCorrectly(
            @ForAll("simpleRecords") List<Map<String, Object>> records,
            @ForAll("columnMappings") Map<String, String> mapping) {
        
        if (records.isEmpty() || mapping.isEmpty()) return;

        // Apply column mapping
        List<Map<String, Object>> mapped = columnMapper.mapColumns(records, mapping);

        // Verify: mapped columns appear with new names
        for (Map<String, Object> record : mapped) {
            for (Map.Entry<String, String> entry : mapping.entrySet()) {
                String originalName = entry.getKey();
                String newName = entry.getValue();
                
                // If original column existed, it should now have the new name
                // Original name should not appear (unless it maps to itself)
                if (!originalName.equals(newName)) {
                    Assertions.assertThat(record.keySet())
                        .as("Original column name should not appear after mapping")
                        .doesNotContain(originalName);
                }
            }
        }

        // Verify: values are preserved
        for (int i = 0; i < records.size(); i++) {
            Map<String, Object> original = records.get(i);
            Map<String, Object> result = mapped.get(i);
            
            for (Map.Entry<String, Object> entry : original.entrySet()) {
                String newKey = mapping.getOrDefault(entry.getKey(), entry.getKey());
                Assertions.assertThat(result.get(newKey))
                    .as("Value should be preserved after mapping")
                    .isEqualTo(entry.getValue());
            }
        }
    }

    /**
     * Property 6: Data Masking Hides Sensitive Values
     * For any column marked for masking, the exported value should not equal 
     * the original value and should follow the masking pattern.
     * 
     * **Feature: db-import-export-tool, Property 6: Data Masking Hides Sensitive Values**
     * **Validates: Requirements 8.3**
     */
    @Property(tries = 100)
    void dataMaskingHidesSensitiveValues(
            @ForAll("emails") String email,
            @ForAll("phones") String phone) {
        
        // Test email masking
        String maskedEmail = (String) dataMasker.mask("email", email, MaskType.EMAIL);
        if (email.contains("@") && email.indexOf("@") > 0) {
            Assertions.assertThat(maskedEmail)
                .as("Masked email should not equal original")
                .isNotEqualTo(email);
            Assertions.assertThat(maskedEmail)
                .as("Masked email should contain @")
                .contains("@");
            Assertions.assertThat(maskedEmail)
                .as("Masked email should contain mask characters")
                .contains("*");
        }

        // Test phone masking
        String maskedPhone = (String) dataMasker.mask("phone", phone, MaskType.PHONE);
        String digits = phone.replaceAll("[^0-9]", "");
        if (digits.length() >= 7) {
            Assertions.assertThat(maskedPhone)
                .as("Masked phone should not equal original")
                .isNotEqualTo(phone);
            Assertions.assertThat(maskedPhone)
                .as("Masked phone should contain mask characters")
                .contains("*");
            Assertions.assertThat(maskedPhone)
                .as("Masked phone should preserve last 4 digits")
                .endsWith(digits.substring(digits.length() - 4));
        }
    }

    /**
     * Property 7: Column Exclusion Removes Specified Columns
     * For any list of excluded columns, the exported data should not contain 
     * any of those columns, and all non-excluded columns should be present.
     * 
     * **Feature: db-import-export-tool, Property 7: Column Exclusion Removes Specified Columns**
     * **Validates: Requirements 8.4**
     */
    @Property(tries = 100)
    void columnExclusionRemovesSpecifiedColumns(
            @ForAll("simpleRecords") List<Map<String, Object>> records,
            @ForAll("columnNames") List<String> excludeColumns) {
        
        if (records.isEmpty()) return;

        // Apply column exclusion
        List<Map<String, Object>> result = columnMapper.excludeColumns(records, excludeColumns);

        // Verify: excluded columns are not present
        Set<String> excludeSet = new HashSet<>(excludeColumns);
        for (Map<String, Object> record : result) {
            for (String excluded : excludeSet) {
                Assertions.assertThat(record.keySet())
                    .as("Excluded column should not be present")
                    .doesNotContain(excluded);
            }
        }

        // Verify: non-excluded columns are preserved
        for (int i = 0; i < records.size(); i++) {
            Map<String, Object> original = records.get(i);
            Map<String, Object> filtered = result.get(i);
            
            for (String key : original.keySet()) {
                if (!excludeSet.contains(key)) {
                    Assertions.assertThat(filtered)
                        .as("Non-excluded column should be present")
                        .containsKey(key);
                    Assertions.assertThat(filtered.get(key))
                        .as("Non-excluded column value should be preserved")
                        .isEqualTo(original.get(key));
                }
            }
        }
    }

    // Providers

    @Provide
    Arbitrary<List<Map<String, Object>>> recordsWithNumericId() {
        return Arbitraries.integers().between(0, 100)
            .flatMap(id -> Arbitraries.strings().alpha().ofMinLength(1).ofMaxLength(10)
                .map(name -> {
                    Map<String, Object> record = new LinkedHashMap<>();
                    record.put("id", id);
                    record.put("name", name);
                    return record;
                }))
            .list().ofMinSize(1).ofMaxSize(50);
    }

    @Provide
    Arbitrary<Integer> filterThresholds() {
        return Arbitraries.integers().between(0, 100);
    }

    @Provide
    Arbitrary<List<Map<String, Object>>> simpleRecords() {
        return Arbitraries.just(null).flatMap(ignored -> {
            Map<String, Object> record = new LinkedHashMap<>();
            record.put("col1", "value1");
            record.put("col2", "value2");
            record.put("col3", "value3");
            return Arbitraries.just(record);
        }).list().ofMinSize(1).ofMaxSize(20);
    }

    @Provide
    Arbitrary<Map<String, String>> columnMappings() {
        return Arbitraries.of(
            Map.of("col1", "new_col1"),
            Map.of("col2", "renamed_col2"),
            Map.of("col1", "a", "col2", "b"),
            Map.of("col3", "column_three")
        );
    }

    @Provide
    Arbitrary<List<String>> columnNames() {
        return Arbitraries.of("col1", "col2", "col3", "nonexistent")
            .list().ofMinSize(0).ofMaxSize(3);
    }

    @Provide
    Arbitrary<String> emails() {
        return Arbitraries.strings().alpha().ofMinLength(1).ofMaxLength(10)
            .flatMap(local -> Arbitraries.strings().alpha().ofMinLength(3).ofMaxLength(10)
                .map(domain -> local + "@" + domain + ".com"));
    }

    @Provide
    Arbitrary<String> phones() {
        return Arbitraries.strings().numeric().ofMinLength(7).ofMaxLength(15);
    }
}

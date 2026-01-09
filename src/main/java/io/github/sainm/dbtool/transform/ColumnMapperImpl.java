package io.github.sainm.dbtool.transform;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Implementation of ColumnMapper for renaming and excluding columns.
 * Requirements: 8.2 - Column mapping (rename columns)
 * Requirements: 8.4 - Column exclusion
 */
public class ColumnMapperImpl implements ColumnMapper {

    @Override
    public Map<String, Object> mapColumns(Map<String, Object> row, Map<String, String> mapping) {
        if (row == null) {
            return null;
        }
        if (mapping == null || mapping.isEmpty()) {
            return new LinkedHashMap<>(row);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            String originalKey = entry.getKey();
            String newKey = mapping.getOrDefault(originalKey, originalKey);
            result.put(newKey, entry.getValue());
        }
        return result;
    }

    @Override
    public List<Map<String, Object>> mapColumns(List<Map<String, Object>> rows, Map<String, String> mapping) {
        if (rows == null) {
            return null;
        }
        if (mapping == null || mapping.isEmpty()) {
            return rows.stream()
                .map(LinkedHashMap::new)
                .collect(Collectors.toList());
        }

        return rows.stream()
            .map(row -> mapColumns(row, mapping))
            .collect(Collectors.toList());
    }

    @Override
    public Map<String, Object> excludeColumns(Map<String, Object> row, List<String> excludeColumns) {
        if (row == null) {
            return null;
        }
        if (excludeColumns == null || excludeColumns.isEmpty()) {
            return new LinkedHashMap<>(row);
        }

        Set<String> excludeSet = new HashSet<>(excludeColumns);
        Map<String, Object> result = new LinkedHashMap<>();
        
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            if (!excludeSet.contains(entry.getKey())) {
                result.put(entry.getKey(), entry.getValue());
            }
        }
        return result;
    }

    @Override
    public List<Map<String, Object>> excludeColumns(List<Map<String, Object>> rows, List<String> excludeColumns) {
        if (rows == null) {
            return null;
        }
        if (excludeColumns == null || excludeColumns.isEmpty()) {
            return rows.stream()
                .map(LinkedHashMap::new)
                .collect(Collectors.toList());
        }

        return rows.stream()
            .map(row -> excludeColumns(row, excludeColumns))
            .collect(Collectors.toList());
    }
}

package io.github.sainm.dbtool.transform;

import java.util.List;
import java.util.Map;

/**
 * Interface for masking sensitive data.
 * Requirements: 8.3 - Data masking for sensitive fields
 */
public interface DataMasker {

    /**
     * Mask a single value based on mask type.
     *
     * @param columnName the column name (for context)
     * @param value the value to mask
     * @param type the type of masking to apply
     * @return masked value
     */
    Object mask(String columnName, Object value, MaskType type);

    /**
     * Mask specified columns in a record.
     *
     * @param row the original row
     * @param maskConfig mapping of column names to mask types
     * @return row with masked values
     */
    Map<String, Object> maskRow(Map<String, Object> row, Map<String, MaskType> maskConfig);

    /**
     * Mask specified columns in multiple records.
     *
     * @param rows the original rows
     * @param maskConfig mapping of column names to mask types
     * @return rows with masked values
     */
    List<Map<String, Object>> maskRows(List<Map<String, Object>> rows, Map<String, MaskType> maskConfig);
}

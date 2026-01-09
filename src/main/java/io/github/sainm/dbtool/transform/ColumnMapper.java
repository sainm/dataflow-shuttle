package io.github.sainm.dbtool.transform;

import java.util.List;
import java.util.Map;

/**
 * Interface for mapping column names during import/export.
 * Requirements: 8.2 - Column mapping (rename columns)
 */
public interface ColumnMapper {

    /**
     * Map column names in a record based on mapping configuration.
     *
     * @param row the original row
     * @param mapping column name mapping (original -> new)
     * @return row with mapped column names
     */
    Map<String, Object> mapColumns(Map<String, Object> row, Map<String, String> mapping);

    /**
     * Map column names in multiple records.
     *
     * @param rows the original rows
     * @param mapping column name mapping (original -> new)
     * @return rows with mapped column names
     */
    List<Map<String, Object>> mapColumns(List<Map<String, Object>> rows, Map<String, String> mapping);

    /**
     * Exclude specified columns from a record.
     * Requirements: 8.4 - Column exclusion
     *
     * @param row the original row
     * @param excludeColumns columns to exclude
     * @return row without excluded columns
     */
    Map<String, Object> excludeColumns(Map<String, Object> row, List<String> excludeColumns);

    /**
     * Exclude specified columns from multiple records.
     *
     * @param rows the original rows
     * @param excludeColumns columns to exclude
     * @return rows without excluded columns
     */
    List<Map<String, Object>> excludeColumns(List<Map<String, Object>> rows, List<String> excludeColumns);
}

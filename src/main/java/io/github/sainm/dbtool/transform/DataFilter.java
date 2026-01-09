package io.github.sainm.dbtool.transform;

import java.util.List;
import java.util.Map;

/**
 * Interface for filtering data using WHERE clauses.
 * Requirements: 8.1 - WHERE conditions for filtering exported data
 */
public interface DataFilter {

    /**
     * Build a SQL WHERE clause from filter criteria.
     *
     * @param criteria the filter criteria
     * @return SQL WHERE clause (without the WHERE keyword)
     */
    String buildWhereClause(FilterCriteria criteria);

    /**
     * Check if a record matches the filter criteria.
     *
     * @param record the record to check
     * @param criteria the filter criteria
     * @return true if the record matches
     */
    boolean matches(Map<String, Object> record, FilterCriteria criteria);

    /**
     * Filter a list of records based on criteria.
     *
     * @param records the records to filter
     * @param criteria the filter criteria
     * @return filtered list of records
     */
    List<Map<String, Object>> filter(List<Map<String, Object>> records, FilterCriteria criteria);
}

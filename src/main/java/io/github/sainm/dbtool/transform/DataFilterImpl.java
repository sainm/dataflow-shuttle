package io.github.sainm.dbtool.transform;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Implementation of DataFilter for building WHERE clauses and filtering records.
 * Requirements: 8.1 - WHERE conditions for filtering exported data
 */
public class DataFilterImpl implements DataFilter {

    @Override
    public String buildWhereClause(FilterCriteria criteria) {
        if (criteria == null || criteria.conditions().isEmpty()) {
            return "";
        }

        List<String> clauses = new ArrayList<>();
        for (FilterCriteria.Condition condition : criteria.conditions()) {
            clauses.add(buildConditionClause(condition));
        }

        String separator = " " + criteria.operator().name() + " ";
        return clauses.stream().collect(Collectors.joining(separator));
    }

    private String buildConditionClause(FilterCriteria.Condition condition) {
        String column = condition.column();
        FilterCriteria.ComparisonOperator op = condition.operator();
        Object value = condition.value();

        return switch (op) {
            case EQUALS, NOT_EQUALS, GREATER_THAN, GREATER_THAN_OR_EQUALS,
                 LESS_THAN, LESS_THAN_OR_EQUALS, LIKE, NOT_LIKE ->
                column + " " + op.getSql() + " " + formatValue(value);
            
            case IN, NOT_IN -> {
                @SuppressWarnings("unchecked")
                List<?> values = (List<?>) value;
                String valueList = values.stream()
                    .map(this::formatValue)
                    .collect(Collectors.joining(", "));
                yield column + " " + op.getSql() + " (" + valueList + ")";
            }
            
            case IS_NULL, IS_NOT_NULL -> column + " " + op.getSql();
            
            case BETWEEN -> column + " BETWEEN " + formatValue(value) + 
                           " AND " + formatValue(condition.secondValue());
        };
    }

    private String formatValue(Object value) {
        if (value == null) {
            return "NULL";
        }
        if (value instanceof Number) {
            return value.toString();
        }
        if (value instanceof Boolean) {
            return (Boolean) value ? "TRUE" : "FALSE";
        }
        // String - escape single quotes
        String str = value.toString();
        return "'" + str.replace("'", "''") + "'";
    }

    @Override
    public boolean matches(Map<String, Object> record, FilterCriteria criteria) {
        if (criteria == null || criteria.conditions().isEmpty()) {
            return true;
        }

        boolean isAnd = criteria.operator() == FilterCriteria.LogicalOperator.AND;
        
        for (FilterCriteria.Condition condition : criteria.conditions()) {
            boolean conditionResult = evaluateCondition(record, condition);
            
            if (isAnd && !conditionResult) {
                return false; // AND: any false means false
            }
            if (!isAnd && conditionResult) {
                return true; // OR: any true means true
            }
        }
        
        return isAnd; // AND: all true means true; OR: all false means false
    }

    private boolean evaluateCondition(Map<String, Object> record, FilterCriteria.Condition condition) {
        Object recordValue = record.get(condition.column());
        Object filterValue = condition.value();
        FilterCriteria.ComparisonOperator op = condition.operator();

        return switch (op) {
            case EQUALS -> compareEquals(recordValue, filterValue);
            case NOT_EQUALS -> !compareEquals(recordValue, filterValue);
            case GREATER_THAN -> compareNumeric(recordValue, filterValue) > 0;
            case GREATER_THAN_OR_EQUALS -> compareNumeric(recordValue, filterValue) >= 0;
            case LESS_THAN -> compareNumeric(recordValue, filterValue) < 0;
            case LESS_THAN_OR_EQUALS -> compareNumeric(recordValue, filterValue) <= 0;
            case LIKE -> matchesLike(recordValue, filterValue);
            case NOT_LIKE -> !matchesLike(recordValue, filterValue);
            case IN -> matchesIn(recordValue, filterValue);
            case NOT_IN -> !matchesIn(recordValue, filterValue);
            case IS_NULL -> recordValue == null;
            case IS_NOT_NULL -> recordValue != null;
            case BETWEEN -> matchesBetween(recordValue, filterValue, condition.secondValue());
        };
    }

    private boolean compareEquals(Object a, Object b) {
        if (a == null && b == null) return true;
        if (a == null || b == null) return false;
        
        // Handle numeric comparison
        if (a instanceof Number && b instanceof Number) {
            return ((Number) a).doubleValue() == ((Number) b).doubleValue();
        }
        
        return a.toString().equals(b.toString());
    }

    private int compareNumeric(Object a, Object b) {
        if (a == null || b == null) {
            return a == null ? (b == null ? 0 : -1) : 1;
        }
        
        if (a instanceof Number && b instanceof Number) {
            return Double.compare(((Number) a).doubleValue(), ((Number) b).doubleValue());
        }
        
        if (a instanceof Comparable && b instanceof Comparable) {
            @SuppressWarnings("unchecked")
            Comparable<Object> ca = (Comparable<Object>) a;
            return ca.compareTo(b);
        }
        
        return a.toString().compareTo(b.toString());
    }

    private boolean matchesLike(Object recordValue, Object pattern) {
        if (recordValue == null || pattern == null) return false;
        
        String str = recordValue.toString();
        String patternStr = pattern.toString();
        
        // Convert SQL LIKE pattern to regex
        String regex = patternStr
            .replace(".", "\\.")
            .replace("*", "\\*")
            .replace("%", ".*")
            .replace("_", ".");
        
        return str.matches(regex);
    }

    private boolean matchesIn(Object recordValue, Object values) {
        if (recordValue == null || values == null) return false;
        
        @SuppressWarnings("unchecked")
        List<?> valueList = (List<?>) values;
        
        for (Object v : valueList) {
            if (compareEquals(recordValue, v)) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesBetween(Object recordValue, Object start, Object end) {
        if (recordValue == null || start == null || end == null) return false;
        
        return compareNumeric(recordValue, start) >= 0 && 
               compareNumeric(recordValue, end) <= 0;
    }

    @Override
    public List<Map<String, Object>> filter(List<Map<String, Object>> records, FilterCriteria criteria) {
        if (criteria == null || criteria.conditions().isEmpty()) {
            return new ArrayList<>(records);
        }
        
        return records.stream()
            .filter(record -> matches(record, criteria))
            .collect(Collectors.toList());
    }
}

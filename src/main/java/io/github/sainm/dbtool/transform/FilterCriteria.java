package io.github.sainm.dbtool.transform;

import java.util.ArrayList;
import java.util.List;

/**
 * Represents filter criteria for building WHERE clauses.
 * Requirements: 8.1 - WHERE conditions for filtering
 */
public record FilterCriteria(
    List<Condition> conditions,
    LogicalOperator operator
) {
    public FilterCriteria {
        if (conditions == null) {
            conditions = new ArrayList<>();
        }
        if (operator == null) {
            operator = LogicalOperator.AND;
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public enum LogicalOperator {
        AND, OR
    }

    public enum ComparisonOperator {
        EQUALS("="),
        NOT_EQUALS("<>"),
        GREATER_THAN(">"),
        GREATER_THAN_OR_EQUALS(">="),
        LESS_THAN("<"),
        LESS_THAN_OR_EQUALS("<="),
        LIKE("LIKE"),
        NOT_LIKE("NOT LIKE"),
        IN("IN"),
        NOT_IN("NOT IN"),
        IS_NULL("IS NULL"),
        IS_NOT_NULL("IS NOT NULL"),
        BETWEEN("BETWEEN");

        private final String sql;

        ComparisonOperator(String sql) {
            this.sql = sql;
        }

        public String getSql() {
            return sql;
        }
    }

    public record Condition(
        String column,
        ComparisonOperator operator,
        Object value,
        Object secondValue // For BETWEEN
    ) {
        public Condition(String column, ComparisonOperator operator, Object value) {
            this(column, operator, value, null);
        }
    }

    public static class Builder {
        private final List<Condition> conditions = new ArrayList<>();
        private LogicalOperator operator = LogicalOperator.AND;

        public Builder and() {
            this.operator = LogicalOperator.AND;
            return this;
        }

        public Builder or() {
            this.operator = LogicalOperator.OR;
            return this;
        }

        public Builder equals(String column, Object value) {
            conditions.add(new Condition(column, ComparisonOperator.EQUALS, value));
            return this;
        }

        public Builder notEquals(String column, Object value) {
            conditions.add(new Condition(column, ComparisonOperator.NOT_EQUALS, value));
            return this;
        }

        public Builder greaterThan(String column, Object value) {
            conditions.add(new Condition(column, ComparisonOperator.GREATER_THAN, value));
            return this;
        }

        public Builder greaterThanOrEquals(String column, Object value) {
            conditions.add(new Condition(column, ComparisonOperator.GREATER_THAN_OR_EQUALS, value));
            return this;
        }

        public Builder lessThan(String column, Object value) {
            conditions.add(new Condition(column, ComparisonOperator.LESS_THAN, value));
            return this;
        }

        public Builder lessThanOrEquals(String column, Object value) {
            conditions.add(new Condition(column, ComparisonOperator.LESS_THAN_OR_EQUALS, value));
            return this;
        }

        public Builder like(String column, String pattern) {
            conditions.add(new Condition(column, ComparisonOperator.LIKE, pattern));
            return this;
        }

        public Builder notLike(String column, String pattern) {
            conditions.add(new Condition(column, ComparisonOperator.NOT_LIKE, pattern));
            return this;
        }

        public Builder in(String column, List<?> values) {
            conditions.add(new Condition(column, ComparisonOperator.IN, values));
            return this;
        }

        public Builder notIn(String column, List<?> values) {
            conditions.add(new Condition(column, ComparisonOperator.NOT_IN, values));
            return this;
        }

        public Builder isNull(String column) {
            conditions.add(new Condition(column, ComparisonOperator.IS_NULL, null));
            return this;
        }

        public Builder isNotNull(String column) {
            conditions.add(new Condition(column, ComparisonOperator.IS_NOT_NULL, null));
            return this;
        }

        public Builder between(String column, Object start, Object end) {
            conditions.add(new Condition(column, ComparisonOperator.BETWEEN, start, end));
            return this;
        }

        public Builder condition(Condition condition) {
            conditions.add(condition);
            return this;
        }

        public FilterCriteria build() {
            return new FilterCriteria(new ArrayList<>(conditions), operator);
        }
    }
}

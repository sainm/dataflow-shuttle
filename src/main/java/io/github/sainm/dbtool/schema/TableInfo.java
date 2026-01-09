package io.github.sainm.dbtool.schema;

import java.util.ArrayList;
import java.util.List;

/**
 * Represents table structure information.
 * Requirements: 7.1, 7.2 - Table DDL and schema information
 */
public record TableInfo(
    String tableName,
    String schema,
    List<ColumnInfo> columns,
    List<IndexInfo> indexes,
    List<ConstraintInfo> constraints,
    PrimaryKeyInfo primaryKey
) {
    public TableInfo {
        if (columns == null) columns = new ArrayList<>();
        if (indexes == null) indexes = new ArrayList<>();
        if (constraints == null) constraints = new ArrayList<>();
    }

    public record ColumnInfo(
        String name,
        String typeName,
        int size,
        int decimalDigits,
        boolean nullable,
        String defaultValue,
        boolean autoIncrement
    ) {}

    public record IndexInfo(
        String name,
        List<String> columns,
        boolean unique
    ) {}

    public record ConstraintInfo(
        String name,
        ConstraintType type,
        List<String> columns,
        String referencedTable,
        List<String> referencedColumns
    ) {}

    public record PrimaryKeyInfo(
        String name,
        List<String> columns
    ) {}

    public enum ConstraintType {
        PRIMARY_KEY, FOREIGN_KEY, UNIQUE, CHECK
    }
}

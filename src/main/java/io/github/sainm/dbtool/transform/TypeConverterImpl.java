package io.github.sainm.dbtool.transform;

import io.github.sainm.dbtool.datasource.DatabaseType;

import java.util.HashMap;
import java.util.Map;

/**
 * Implementation of TypeConverter for cross-database type mapping.
 * Requirements: 9.2 - Handle data type mapping between different database vendors
 */
public class TypeConverterImpl implements TypeConverter {

    // Canonical type names for normalization
    private static final String CANONICAL_INT = "INTEGER";
    private static final String CANONICAL_BIGINT = "BIGINT";
    private static final String CANONICAL_SMALLINT = "SMALLINT";
    private static final String CANONICAL_DECIMAL = "DECIMAL";
    private static final String CANONICAL_FLOAT = "FLOAT";
    private static final String CANONICAL_DOUBLE = "DOUBLE";
    private static final String CANONICAL_VARCHAR = "VARCHAR";
    private static final String CANONICAL_CHAR = "CHAR";
    private static final String CANONICAL_TEXT = "TEXT";
    private static final String CANONICAL_BLOB = "BLOB";
    private static final String CANONICAL_BOOLEAN = "BOOLEAN";
    private static final String CANONICAL_DATE = "DATE";
    private static final String CANONICAL_TIME = "TIME";
    private static final String CANONICAL_TIMESTAMP = "TIMESTAMP";
    private static final String CANONICAL_DATETIME = "DATETIME";

    // Type mappings per database
    private static final Map<DatabaseType, Map<String, String>> TYPE_MAPPINGS = new HashMap<>();

    static {
        // MySQL mappings
        Map<String, String> mysqlTypes = new HashMap<>();
        mysqlTypes.put(CANONICAL_INT, "INT");
        mysqlTypes.put(CANONICAL_BIGINT, "BIGINT");
        mysqlTypes.put(CANONICAL_SMALLINT, "SMALLINT");
        mysqlTypes.put(CANONICAL_DECIMAL, "DECIMAL");
        mysqlTypes.put(CANONICAL_FLOAT, "FLOAT");
        mysqlTypes.put(CANONICAL_DOUBLE, "DOUBLE");
        mysqlTypes.put(CANONICAL_VARCHAR, "VARCHAR");
        mysqlTypes.put(CANONICAL_CHAR, "CHAR");
        mysqlTypes.put(CANONICAL_TEXT, "TEXT");
        mysqlTypes.put(CANONICAL_BLOB, "BLOB");
        mysqlTypes.put(CANONICAL_BOOLEAN, "TINYINT(1)");
        mysqlTypes.put(CANONICAL_DATE, "DATE");
        mysqlTypes.put(CANONICAL_TIME, "TIME");
        mysqlTypes.put(CANONICAL_TIMESTAMP, "TIMESTAMP");
        mysqlTypes.put(CANONICAL_DATETIME, "DATETIME");
        TYPE_MAPPINGS.put(DatabaseType.MYSQL, mysqlTypes);

        // PostgreSQL mappings
        Map<String, String> pgTypes = new HashMap<>();
        pgTypes.put(CANONICAL_INT, "INTEGER");
        pgTypes.put(CANONICAL_BIGINT, "BIGINT");
        pgTypes.put(CANONICAL_SMALLINT, "SMALLINT");
        pgTypes.put(CANONICAL_DECIMAL, "NUMERIC");
        pgTypes.put(CANONICAL_FLOAT, "REAL");
        pgTypes.put(CANONICAL_DOUBLE, "DOUBLE PRECISION");
        pgTypes.put(CANONICAL_VARCHAR, "VARCHAR");
        pgTypes.put(CANONICAL_CHAR, "CHAR");
        pgTypes.put(CANONICAL_TEXT, "TEXT");
        pgTypes.put(CANONICAL_BLOB, "BYTEA");
        pgTypes.put(CANONICAL_BOOLEAN, "BOOLEAN");
        pgTypes.put(CANONICAL_DATE, "DATE");
        pgTypes.put(CANONICAL_TIME, "TIME");
        pgTypes.put(CANONICAL_TIMESTAMP, "TIMESTAMP");
        pgTypes.put(CANONICAL_DATETIME, "TIMESTAMP");
        TYPE_MAPPINGS.put(DatabaseType.POSTGRESQL, pgTypes);

        // Oracle mappings
        Map<String, String> oracleTypes = new HashMap<>();
        oracleTypes.put(CANONICAL_INT, "NUMBER(10)");
        oracleTypes.put(CANONICAL_BIGINT, "NUMBER(19)");
        oracleTypes.put(CANONICAL_SMALLINT, "NUMBER(5)");
        oracleTypes.put(CANONICAL_DECIMAL, "NUMBER");
        oracleTypes.put(CANONICAL_FLOAT, "BINARY_FLOAT");
        oracleTypes.put(CANONICAL_DOUBLE, "BINARY_DOUBLE");
        oracleTypes.put(CANONICAL_VARCHAR, "VARCHAR2");
        oracleTypes.put(CANONICAL_CHAR, "CHAR");
        oracleTypes.put(CANONICAL_TEXT, "CLOB");
        oracleTypes.put(CANONICAL_BLOB, "BLOB");
        oracleTypes.put(CANONICAL_BOOLEAN, "NUMBER(1)");
        oracleTypes.put(CANONICAL_DATE, "DATE");
        oracleTypes.put(CANONICAL_TIME, "DATE");
        oracleTypes.put(CANONICAL_TIMESTAMP, "TIMESTAMP");
        oracleTypes.put(CANONICAL_DATETIME, "TIMESTAMP");
        TYPE_MAPPINGS.put(DatabaseType.ORACLE, oracleTypes);

        // SQL Server mappings
        Map<String, String> sqlServerTypes = new HashMap<>();
        sqlServerTypes.put(CANONICAL_INT, "INT");
        sqlServerTypes.put(CANONICAL_BIGINT, "BIGINT");
        sqlServerTypes.put(CANONICAL_SMALLINT, "SMALLINT");
        sqlServerTypes.put(CANONICAL_DECIMAL, "DECIMAL");
        sqlServerTypes.put(CANONICAL_FLOAT, "REAL");
        sqlServerTypes.put(CANONICAL_DOUBLE, "FLOAT");
        sqlServerTypes.put(CANONICAL_VARCHAR, "NVARCHAR");
        sqlServerTypes.put(CANONICAL_CHAR, "NCHAR");
        sqlServerTypes.put(CANONICAL_TEXT, "NVARCHAR(MAX)");
        sqlServerTypes.put(CANONICAL_BLOB, "VARBINARY(MAX)");
        sqlServerTypes.put(CANONICAL_BOOLEAN, "BIT");
        sqlServerTypes.put(CANONICAL_DATE, "DATE");
        sqlServerTypes.put(CANONICAL_TIME, "TIME");
        sqlServerTypes.put(CANONICAL_TIMESTAMP, "DATETIME2");
        sqlServerTypes.put(CANONICAL_DATETIME, "DATETIME2");
        TYPE_MAPPINGS.put(DatabaseType.SQLSERVER, sqlServerTypes);

        // H2 mappings
        Map<String, String> h2Types = new HashMap<>();
        h2Types.put(CANONICAL_INT, "INT");
        h2Types.put(CANONICAL_BIGINT, "BIGINT");
        h2Types.put(CANONICAL_SMALLINT, "SMALLINT");
        h2Types.put(CANONICAL_DECIMAL, "DECIMAL");
        h2Types.put(CANONICAL_FLOAT, "REAL");
        h2Types.put(CANONICAL_DOUBLE, "DOUBLE");
        h2Types.put(CANONICAL_VARCHAR, "VARCHAR");
        h2Types.put(CANONICAL_CHAR, "CHAR");
        h2Types.put(CANONICAL_TEXT, "CLOB");
        h2Types.put(CANONICAL_BLOB, "BLOB");
        h2Types.put(CANONICAL_BOOLEAN, "BOOLEAN");
        h2Types.put(CANONICAL_DATE, "DATE");
        h2Types.put(CANONICAL_TIME, "TIME");
        h2Types.put(CANONICAL_TIMESTAMP, "TIMESTAMP");
        h2Types.put(CANONICAL_DATETIME, "TIMESTAMP");
        TYPE_MAPPINGS.put(DatabaseType.H2, h2Types);
    }

    @Override
    public String convertType(String sourceType, DatabaseType source, DatabaseType target) {
        return convertType(sourceType, 0, 0, source, target);
    }

    @Override
    public String convertType(String sourceType, int size, int decimalDigits, 
                             DatabaseType source, DatabaseType target) {
        if (sourceType == null || sourceType.isBlank()) {
            return sourceType;
        }

        // If same database, return as-is
        if (source == target) {
            return formatTypeWithSize(sourceType, size, decimalDigits);
        }

        // Normalize to canonical type
        String canonical = normalizeToCanonical(sourceType.toUpperCase());
        
        // Get target type
        Map<String, String> targetTypes = TYPE_MAPPINGS.get(target);
        if (targetTypes == null) {
            return formatTypeWithSize(sourceType, size, decimalDigits);
        }

        String targetType = targetTypes.getOrDefault(canonical, sourceType);
        
        // Apply size if needed
        return formatTypeWithSize(targetType, size, decimalDigits);
    }

    @Override
    public boolean isConversionSupported(String sourceType, DatabaseType source, DatabaseType target) {
        if (sourceType == null || source == null || target == null) {
            return false;
        }
        
        String canonical = normalizeToCanonical(sourceType.toUpperCase());
        Map<String, String> targetTypes = TYPE_MAPPINGS.get(target);
        
        return targetTypes != null && targetTypes.containsKey(canonical);
    }

    private String normalizeToCanonical(String type) {
        // Remove size specifications for comparison
        String baseType = type.replaceAll("\\(.*\\)", "").trim();
        
        // Map common variations to canonical names
        return switch (baseType) {
            case "INT", "INTEGER", "INT4" -> CANONICAL_INT;
            case "BIGINT", "INT8" -> CANONICAL_BIGINT;
            case "SMALLINT", "INT2", "TINYINT" -> CANONICAL_SMALLINT;
            case "DECIMAL", "NUMERIC", "NUMBER" -> CANONICAL_DECIMAL;
            case "FLOAT", "REAL", "FLOAT4" -> CANONICAL_FLOAT;
            case "DOUBLE", "DOUBLE PRECISION", "FLOAT8" -> CANONICAL_DOUBLE;
            case "VARCHAR", "VARCHAR2", "NVARCHAR", "CHARACTER VARYING" -> CANONICAL_VARCHAR;
            case "CHAR", "NCHAR", "CHARACTER" -> CANONICAL_CHAR;
            case "TEXT", "CLOB", "LONGTEXT", "MEDIUMTEXT" -> CANONICAL_TEXT;
            case "BLOB", "BYTEA", "VARBINARY", "LONGBLOB" -> CANONICAL_BLOB;
            case "BOOLEAN", "BOOL", "BIT" -> CANONICAL_BOOLEAN;
            case "DATE" -> CANONICAL_DATE;
            case "TIME" -> CANONICAL_TIME;
            case "TIMESTAMP", "DATETIME2" -> CANONICAL_TIMESTAMP;
            case "DATETIME" -> CANONICAL_DATETIME;
            default -> baseType;
        };
    }

    private String formatTypeWithSize(String type, int size, int decimalDigits) {
        // Don't add size if already present or not needed
        if (type.contains("(") || size <= 0) {
            return type;
        }

        String baseType = type.toUpperCase();
        
        // Types that need size
        if (baseType.equals("VARCHAR") || baseType.equals("CHAR") || 
            baseType.equals("NVARCHAR") || baseType.equals("NCHAR") ||
            baseType.equals("VARCHAR2")) {
            return type + "(" + size + ")";
        }
        
        // Numeric types with precision
        if (baseType.equals("DECIMAL") || baseType.equals("NUMERIC") || 
            baseType.equals("NUMBER")) {
            if (decimalDigits > 0) {
                return type + "(" + size + "," + decimalDigits + ")";
            }
            return type + "(" + size + ")";
        }
        
        return type;
    }
}

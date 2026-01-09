package io.github.sainm.dbtool.schema;

import io.github.sainm.dbtool.datasource.DatabaseType;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Implementation of DdlGenerator for generating DDL statements.
 * Requirements: 7.1, 7.2, 7.4 - DDL generation with database-specific syntax
 */
public class DdlGeneratorImpl implements DdlGenerator {

    private final DatabaseType databaseType;

    public DdlGeneratorImpl(DatabaseType databaseType) {
        this.databaseType = databaseType != null ? databaseType : DatabaseType.H2;
    }

    @Override
    public String generateCreateTable(TableInfo tableInfo) {
        StringBuilder ddl = new StringBuilder();
        ddl.append("CREATE TABLE ").append(escapeIdentifier(tableInfo.tableName())).append(" (\n");

        List<String> columnDefs = tableInfo.columns().stream()
            .map(this::generateColumnDefinition)
            .collect(Collectors.toList());

        // Add primary key constraint inline if present
        if (tableInfo.primaryKey() != null && !tableInfo.primaryKey().columns().isEmpty()) {
            String pkColumns = tableInfo.primaryKey().columns().stream()
                .map(this::escapeIdentifier)
                .collect(Collectors.joining(", "));
            columnDefs.add("  PRIMARY KEY (" + pkColumns + ")");
        }

        ddl.append(String.join(",\n", columnDefs));
        ddl.append("\n)");
        ddl.append(getTableSuffix());
        ddl.append(";");

        return ddl.toString();
    }

    private String generateColumnDefinition(TableInfo.ColumnInfo column) {
        StringBuilder def = new StringBuilder("  ");
        def.append(escapeIdentifier(column.name())).append(" ");
        def.append(mapDataType(column.typeName(), column.size(), column.decimalDigits()));

        if (column.autoIncrement()) {
            def.append(getAutoIncrementSyntax());
        }

        if (!column.nullable()) {
            def.append(" NOT NULL");
        }

        if (column.defaultValue() != null && !column.defaultValue().isEmpty()) {
            def.append(" DEFAULT ").append(column.defaultValue());
        }

        return def.toString();
    }

    @Override
    public String generateCreateIndexes(TableInfo tableInfo) {
        if (tableInfo.indexes().isEmpty()) {
            return "";
        }

        StringBuilder ddl = new StringBuilder();
        for (TableInfo.IndexInfo index : tableInfo.indexes()) {
            ddl.append(generateCreateIndex(tableInfo.tableName(), index));
            ddl.append("\n");
        }
        return ddl.toString().trim();
    }

    private String generateCreateIndex(String tableName, TableInfo.IndexInfo index) {
        StringBuilder ddl = new StringBuilder("CREATE ");
        if (index.unique()) {
            ddl.append("UNIQUE ");
        }
        ddl.append("INDEX ").append(escapeIdentifier(index.name()));
        ddl.append(" ON ").append(escapeIdentifier(tableName));
        ddl.append(" (");
        ddl.append(index.columns().stream()
            .map(this::escapeIdentifier)
            .collect(Collectors.joining(", ")));
        ddl.append(");");
        return ddl.toString();
    }

    @Override
    public String generateConstraints(TableInfo tableInfo) {
        if (tableInfo.constraints().isEmpty()) {
            return "";
        }

        StringBuilder ddl = new StringBuilder();
        for (TableInfo.ConstraintInfo constraint : tableInfo.constraints()) {
            if (constraint.type() == TableInfo.ConstraintType.FOREIGN_KEY) {
                ddl.append(generateForeignKey(tableInfo.tableName(), constraint));
                ddl.append("\n");
            } else if (constraint.type() == TableInfo.ConstraintType.UNIQUE) {
                ddl.append(generateUniqueConstraint(tableInfo.tableName(), constraint));
                ddl.append("\n");
            }
        }
        return ddl.toString().trim();
    }

    private String generateForeignKey(String tableName, TableInfo.ConstraintInfo constraint) {
        StringBuilder ddl = new StringBuilder("ALTER TABLE ");
        ddl.append(escapeIdentifier(tableName));
        ddl.append(" ADD CONSTRAINT ").append(escapeIdentifier(constraint.name()));
        ddl.append(" FOREIGN KEY (");
        ddl.append(constraint.columns().stream()
            .map(this::escapeIdentifier)
            .collect(Collectors.joining(", ")));
        ddl.append(") REFERENCES ").append(escapeIdentifier(constraint.referencedTable()));
        ddl.append(" (");
        ddl.append(constraint.referencedColumns().stream()
            .map(this::escapeIdentifier)
            .collect(Collectors.joining(", ")));
        ddl.append(");");
        return ddl.toString();
    }

    private String generateUniqueConstraint(String tableName, TableInfo.ConstraintInfo constraint) {
        StringBuilder ddl = new StringBuilder("ALTER TABLE ");
        ddl.append(escapeIdentifier(tableName));
        ddl.append(" ADD CONSTRAINT ").append(escapeIdentifier(constraint.name()));
        ddl.append(" UNIQUE (");
        ddl.append(constraint.columns().stream()
            .map(this::escapeIdentifier)
            .collect(Collectors.joining(", ")));
        ddl.append(");");
        return ddl.toString();
    }

    @Override
    public String generateDropTable(String tableName, boolean cascade) {
        StringBuilder ddl = new StringBuilder("DROP TABLE ");
        if (databaseType == DatabaseType.POSTGRESQL) {
            ddl.append("IF EXISTS ");
        }
        ddl.append(escapeIdentifier(tableName));
        if (cascade && (databaseType == DatabaseType.POSTGRESQL || databaseType == DatabaseType.ORACLE)) {
            ddl.append(" CASCADE");
        }
        ddl.append(";");
        return ddl.toString();
    }

    @Override
    public String generateCompleteDdl(TableInfo tableInfo) {
        StringBuilder ddl = new StringBuilder();
        
        // CREATE TABLE
        ddl.append(generateCreateTable(tableInfo));
        ddl.append("\n\n");

        // CREATE INDEXES
        String indexes = generateCreateIndexes(tableInfo);
        if (!indexes.isEmpty()) {
            ddl.append(indexes);
            ddl.append("\n\n");
        }

        // ADD CONSTRAINTS
        String constraints = generateConstraints(tableInfo);
        if (!constraints.isEmpty()) {
            ddl.append(constraints);
        }

        return ddl.toString().trim();
    }

    @Override
    public DatabaseType getDatabaseType() {
        return databaseType;
    }

    private String escapeIdentifier(String identifier) {
        return switch (databaseType) {
            case MYSQL -> "`" + identifier + "`";
            case POSTGRESQL, ORACLE -> "\"" + identifier + "\"";
            case SQLSERVER -> "[" + identifier + "]";
            case H2 -> "\"" + identifier + "\"";
        };
    }

    private String mapDataType(String typeName, int size, int decimalDigits) {
        String baseType = typeName.toUpperCase();
        
        // If type already has size specification, return as-is
        if (baseType.contains("(")) {
            return baseType;
        }
        
        // Handle types that need size
        if (baseType.contains("CHAR") || baseType.contains("VARCHAR") || 
            baseType.contains("CHARACTER VARYING")) {
            if (size > 0) {
                return baseType + "(" + size + ")";
            }
            return baseType + "(255)"; // Default size
        }
        if (baseType.contains("DECIMAL") || baseType.contains("NUMERIC")) {
            if (size > 0) {
                if (decimalDigits > 0) {
                    return baseType + "(" + size + "," + decimalDigits + ")";
                }
                return baseType + "(" + size + ")";
            }
        }
        
        return baseType;
    }

    private String getAutoIncrementSyntax() {
        return switch (databaseType) {
            case MYSQL -> " AUTO_INCREMENT";
            case POSTGRESQL -> ""; // Use SERIAL type instead
            case SQLSERVER -> " IDENTITY(1,1)";
            case ORACLE -> ""; // Use sequence
            case H2 -> " AUTO_INCREMENT";
        };
    }

    private String getTableSuffix() {
        return switch (databaseType) {
            case MYSQL -> " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4";
            default -> "";
        };
    }
}

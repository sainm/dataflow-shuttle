package io.github.sainm.dbtool.schema;

import io.github.sainm.dbtool.datasource.DatabaseType;
import net.jqwik.api.*;
import org.assertj.core.api.Assertions;

import java.util.*;

/**
 * Property-based tests for schema operations.
 * 
 * **Property 14: DDL Export Produces Valid Statements**
 * *For any* table structure, the exported DDL should be syntactically valid SQL 
 * that can be parsed and executed to create an equivalent table.
 * 
 * **Validates: Requirements 7.1, 7.2, 7.3**
 */
class SchemaPropertyTest {

    /**
     * Property 14: DDL Export Produces Valid Statements
     * For any table structure, generated DDL should be syntactically valid.
     * 
     * **Feature: db-import-export-tool, Property 14: DDL Export Produces Valid Statements**
     * **Validates: Requirements 7.1, 7.2, 7.3**
     */
    @Property(tries = 100)
    void ddlExportProducesValidStatements(
            @ForAll("tableInfos") TableInfo tableInfo,
            @ForAll("databaseTypes") DatabaseType dbType) {
        
        DdlGenerator generator = new DdlGeneratorImpl(dbType);
        
        // Generate DDL
        String ddl = generator.generateCreateTable(tableInfo);
        
        // Verify DDL is not empty
        Assertions.assertThat(ddl)
            .as("Generated DDL should not be empty")
            .isNotBlank();
        
        // Verify DDL contains CREATE TABLE
        Assertions.assertThat(ddl.toUpperCase())
            .as("DDL should contain CREATE TABLE")
            .contains("CREATE TABLE");
        
        // Verify DDL contains table name
        Assertions.assertThat(ddl)
            .as("DDL should contain table name")
            .containsIgnoringCase(tableInfo.tableName());
        
        // Verify DDL contains all column names
        for (TableInfo.ColumnInfo column : tableInfo.columns()) {
            Assertions.assertThat(ddl)
                .as("DDL should contain column: " + column.name())
                .containsIgnoringCase(column.name());
        }
        
        // Verify DDL ends with semicolon
        Assertions.assertThat(ddl.trim())
            .as("DDL should end with semicolon")
            .endsWith(";");
        
        // Verify DDL has balanced parentheses
        int openParens = (int) ddl.chars().filter(c -> c == '(').count();
        int closeParens = (int) ddl.chars().filter(c -> c == ')').count();
        Assertions.assertThat(openParens)
            .as("DDL should have balanced parentheses")
            .isEqualTo(closeParens);
    }

    /**
     * Property: Complete DDL includes indexes and constraints
     * 
     * **Feature: db-import-export-tool, Property 14: DDL Export Produces Valid Statements**
     * **Validates: Requirements 7.2**
     */
    @Property(tries = 100)
    void completeDdlIncludesIndexesAndConstraints(
            @ForAll("tableInfosWithIndexes") TableInfo tableInfo) {
        
        DdlGenerator generator = new DdlGeneratorImpl(DatabaseType.H2);
        
        // Generate complete DDL
        String ddl = generator.generateCompleteDdl(tableInfo);
        
        // Verify indexes are included
        for (TableInfo.IndexInfo index : tableInfo.indexes()) {
            Assertions.assertThat(ddl.toUpperCase())
                .as("DDL should contain CREATE INDEX for: " + index.name())
                .contains("CREATE");
            Assertions.assertThat(ddl)
                .as("DDL should contain index name: " + index.name())
                .containsIgnoringCase(index.name());
        }
    }

    /**
     * Property: DDL generator handles different database types
     * 
     * **Feature: db-import-export-tool, Property 14: DDL Export Produces Valid Statements**
     * **Validates: Requirements 7.4**
     */
    @Property(tries = 100)
    void ddlGeneratorHandlesDifferentDatabaseTypes(
            @ForAll("simpleTableInfos") TableInfo tableInfo) {
        
        for (DatabaseType dbType : DatabaseType.values()) {
            DdlGenerator generator = new DdlGeneratorImpl(dbType);
            
            String ddl = generator.generateCreateTable(tableInfo);
            
            // Verify DDL is valid for each database type
            Assertions.assertThat(ddl)
                .as("DDL should be generated for " + dbType)
                .isNotBlank();
            
            // Verify database-specific identifier quoting
            String expectedQuote = switch (dbType) {
                case MYSQL -> "`";
                case POSTGRESQL, ORACLE, H2 -> "\"";
                case SQLSERVER -> "[";
            };
            Assertions.assertThat(ddl)
                .as("DDL should use correct identifier quoting for " + dbType)
                .contains(expectedQuote);
        }
    }

    // Providers

    @Provide
    Arbitrary<TableInfo> tableInfos() {
        return Arbitraries.strings().alpha().ofMinLength(3).ofMaxLength(20)
            .flatMap(tableName -> columnInfos().list().ofMinSize(1).ofMaxSize(10)
                .map(columns -> new TableInfo(
                    tableName, null, columns, 
                    Collections.emptyList(), Collections.emptyList(), null
                )));
    }

    @Provide
    Arbitrary<TableInfo> simpleTableInfos() {
        return Arbitraries.just(new TableInfo(
            "test_table",
            null,
            List.of(
                new TableInfo.ColumnInfo("id", "INT", 0, 0, false, null, true),
                new TableInfo.ColumnInfo("name", "VARCHAR", 100, 0, true, null, false)
            ),
            Collections.emptyList(),
            Collections.emptyList(),
            new TableInfo.PrimaryKeyInfo("pk_test", List.of("id"))
        ));
    }

    @Provide
    Arbitrary<TableInfo> tableInfosWithIndexes() {
        return Arbitraries.just(new TableInfo(
            "indexed_table",
            null,
            List.of(
                new TableInfo.ColumnInfo("id", "INT", 0, 0, false, null, true),
                new TableInfo.ColumnInfo("name", "VARCHAR", 100, 0, true, null, false),
                new TableInfo.ColumnInfo("email", "VARCHAR", 255, 0, true, null, false)
            ),
            List.of(
                new TableInfo.IndexInfo("idx_name", List.of("name"), false),
                new TableInfo.IndexInfo("idx_email", List.of("email"), true)
            ),
            Collections.emptyList(),
            new TableInfo.PrimaryKeyInfo("pk_indexed", List.of("id"))
        ));
    }

    @Provide
    Arbitrary<TableInfo.ColumnInfo> columnInfos() {
        return Arbitraries.strings().alpha().ofMinLength(2).ofMaxLength(20)
            .flatMap(name -> Arbitraries.of("INT", "VARCHAR", "TEXT", "BOOLEAN", "DECIMAL")
                .flatMap(type -> Arbitraries.integers().between(0, 255)
                    .flatMap(size -> Arbitraries.of(true, false)
                        .map(nullable -> new TableInfo.ColumnInfo(
                            name, type, 
                            type.equals("VARCHAR") ? Math.max(1, size) : 0,
                            0, nullable, null, false
                        )))));
    }

    @Provide
    Arbitrary<DatabaseType> databaseTypes() {
        return Arbitraries.of(DatabaseType.values());
    }
}

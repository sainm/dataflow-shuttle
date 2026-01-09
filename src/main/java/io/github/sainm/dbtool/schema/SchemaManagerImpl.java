package io.github.sainm.dbtool.schema;

import io.github.sainm.dbtool.datasource.DataSourceManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Implementation of SchemaManager for database schema operations.
 * Requirements: 7.1, 7.2 - Export table DDL and schema
 */
public class SchemaManagerImpl implements SchemaManager {

    private static final Logger logger = LoggerFactory.getLogger(SchemaManagerImpl.class);

    private final DataSourceManager dataSourceManager;
    private final DdlGenerator ddlGenerator;

    public SchemaManagerImpl(DataSourceManager dataSourceManager) {
        this.dataSourceManager = Objects.requireNonNull(dataSourceManager);
        this.ddlGenerator = new DdlGeneratorImpl(dataSourceManager.getDatabaseType());
    }

    @Override
    public TableInfo getTableInfo(String tableName) {
        Objects.requireNonNull(tableName, "Table name cannot be null");

        try (Connection conn = dataSourceManager.getConnection()) {
            DatabaseMetaData metaData = conn.getMetaData();
            
            List<TableInfo.ColumnInfo> columns = getColumns(metaData, tableName);
            List<TableInfo.IndexInfo> indexes = getIndexes(metaData, tableName);
            List<TableInfo.ConstraintInfo> constraints = getConstraints(metaData, tableName);
            TableInfo.PrimaryKeyInfo primaryKey = getPrimaryKey(metaData, tableName);

            return new TableInfo(tableName, null, columns, indexes, constraints, primaryKey);

        } catch (SQLException e) {
            throw new SchemaException("Failed to get table info: " + tableName, e);
        }
    }

    private List<TableInfo.ColumnInfo> getColumns(DatabaseMetaData metaData, String tableName) throws SQLException {
        List<TableInfo.ColumnInfo> columns = new ArrayList<>();
        
        try (ResultSet rs = metaData.getColumns(null, null, tableName, null)) {
            while (rs.next()) {
                columns.add(new TableInfo.ColumnInfo(
                    rs.getString("COLUMN_NAME"),
                    rs.getString("TYPE_NAME"),
                    rs.getInt("COLUMN_SIZE"),
                    rs.getInt("DECIMAL_DIGITS"),
                    "YES".equals(rs.getString("IS_NULLABLE")),
                    rs.getString("COLUMN_DEF"),
                    "YES".equals(rs.getString("IS_AUTOINCREMENT"))
                ));
            }
        }
        
        return columns;
    }

    private List<TableInfo.IndexInfo> getIndexes(DatabaseMetaData metaData, String tableName) throws SQLException {
        List<TableInfo.IndexInfo> indexes = new ArrayList<>();
        
        try (ResultSet rs = metaData.getIndexInfo(null, null, tableName, false, false)) {
            String currentIndexName = null;
            List<String> currentColumns = new ArrayList<>();
            boolean currentUnique = false;

            while (rs.next()) {
                String indexName = rs.getString("INDEX_NAME");
                if (indexName == null) continue; // Skip table statistics

                if (!indexName.equals(currentIndexName)) {
                    if (currentIndexName != null) {
                        indexes.add(new TableInfo.IndexInfo(currentIndexName, new ArrayList<>(currentColumns), currentUnique));
                    }
                    currentIndexName = indexName;
                    currentColumns.clear();
                    currentUnique = !rs.getBoolean("NON_UNIQUE");
                }
                currentColumns.add(rs.getString("COLUMN_NAME"));
            }

            if (currentIndexName != null) {
                indexes.add(new TableInfo.IndexInfo(currentIndexName, currentColumns, currentUnique));
            }
        }
        
        return indexes;
    }

    private List<TableInfo.ConstraintInfo> getConstraints(DatabaseMetaData metaData, String tableName) throws SQLException {
        List<TableInfo.ConstraintInfo> constraints = new ArrayList<>();
        
        // Get foreign keys
        try (ResultSet rs = metaData.getImportedKeys(null, null, tableName)) {
            String currentFkName = null;
            List<String> currentColumns = new ArrayList<>();
            List<String> currentRefColumns = new ArrayList<>();
            String currentRefTable = null;

            while (rs.next()) {
                String fkName = rs.getString("FK_NAME");
                
                if (!Objects.equals(fkName, currentFkName)) {
                    if (currentFkName != null) {
                        constraints.add(new TableInfo.ConstraintInfo(
                            currentFkName,
                            TableInfo.ConstraintType.FOREIGN_KEY,
                            new ArrayList<>(currentColumns),
                            currentRefTable,
                            new ArrayList<>(currentRefColumns)
                        ));
                    }
                    currentFkName = fkName;
                    currentColumns.clear();
                    currentRefColumns.clear();
                    currentRefTable = rs.getString("PKTABLE_NAME");
                }
                currentColumns.add(rs.getString("FKCOLUMN_NAME"));
                currentRefColumns.add(rs.getString("PKCOLUMN_NAME"));
            }

            if (currentFkName != null) {
                constraints.add(new TableInfo.ConstraintInfo(
                    currentFkName,
                    TableInfo.ConstraintType.FOREIGN_KEY,
                    currentColumns,
                    currentRefTable,
                    currentRefColumns
                ));
            }
        }
        
        return constraints;
    }

    private TableInfo.PrimaryKeyInfo getPrimaryKey(DatabaseMetaData metaData, String tableName) throws SQLException {
        List<String> pkColumns = new ArrayList<>();
        String pkName = null;
        
        try (ResultSet rs = metaData.getPrimaryKeys(null, null, tableName)) {
            while (rs.next()) {
                if (pkName == null) {
                    pkName = rs.getString("PK_NAME");
                }
                pkColumns.add(rs.getString("COLUMN_NAME"));
            }
        }
        
        if (pkColumns.isEmpty()) {
            return null;
        }
        return new TableInfo.PrimaryKeyInfo(pkName, pkColumns);
    }

    @Override
    public List<String> listTables() {
        return listTables(null);
    }

    @Override
    public List<String> listTables(String schema) {
        List<String> tables = new ArrayList<>();
        
        try (Connection conn = dataSourceManager.getConnection()) {
            DatabaseMetaData metaData = conn.getMetaData();
            
            try (ResultSet rs = metaData.getTables(null, schema, "%", new String[]{"TABLE"})) {
                while (rs.next()) {
                    tables.add(rs.getString("TABLE_NAME"));
                }
            }
        } catch (SQLException e) {
            throw new SchemaException("Failed to list tables", e);
        }
        
        return tables;
    }

    @Override
    public boolean tableExists(String tableName) {
        try (Connection conn = dataSourceManager.getConnection()) {
            DatabaseMetaData metaData = conn.getMetaData();
            
            try (ResultSet rs = metaData.getTables(null, null, tableName, new String[]{"TABLE"})) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new SchemaException("Failed to check table existence: " + tableName, e);
        }
    }

    @Override
    public void createTable(TableInfo tableInfo) {
        String ddl = ddlGenerator.generateCompleteDdl(tableInfo);
        
        try (Connection conn = dataSourceManager.getConnection();
             Statement stmt = conn.createStatement()) {
            
            // Execute each statement separately
            for (String sql : ddl.split(";")) {
                sql = sql.trim();
                if (!sql.isEmpty()) {
                    stmt.execute(sql);
                }
            }
            
            logger.info("Created table: {}", tableInfo.tableName());
        } catch (SQLException e) {
            throw new SchemaException("Failed to create table: " + tableInfo.tableName(), e);
        }
    }

    @Override
    public void dropTable(String tableName, boolean cascade) {
        String ddl = ddlGenerator.generateDropTable(tableName, cascade);
        
        try (Connection conn = dataSourceManager.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute(ddl);
            logger.info("Dropped table: {}", tableName);
        } catch (SQLException e) {
            throw new SchemaException("Failed to drop table: " + tableName, e);
        }
    }

    /**
     * Get the DDL generator for direct DDL generation.
     */
    public DdlGenerator getDdlGenerator() {
        return ddlGenerator;
    }
}

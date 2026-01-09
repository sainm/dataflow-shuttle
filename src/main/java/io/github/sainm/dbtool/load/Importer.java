package io.github.sainm.dbtool.load;

import java.io.InputStream;
import java.nio.file.Path;

/**
 * Interface for importing data into database tables.
 * Requirements: 3.1, 3.2, 3.3 - Import from CSV, JSON, SQL
 * Requirements: 3.4 - Batch insert support
 * Requirements: 3.5 - Transaction rollback support
 */
public interface Importer {

    /**
     * Import data from a file into a table.
     * Requirements: 3.1, 3.2 - Import from CSV/JSON files
     *
     * @param filePath path to the import file
     * @param tableName target table name
     * @param options import options
     * @return import result with row counts
     * @throws ImportException if import fails
     */
    ImportResult importFromFile(Path filePath, String tableName, ImportOptions options);

    /**
     * Import data from an input stream.
     * Requirements: 3.1, 3.2 - Import from CSV/JSON streams
     *
     * @param stream input stream containing data
     * @param tableName target table name
     * @param format format of the input data
     * @param options import options
     * @return import result with row counts
     * @throws ImportException if import fails
     */
    ImportResult importFromStream(InputStream stream, String tableName, 
                                  ImportFormat format, ImportOptions options);

    /**
     * Execute SQL statements from a file.
     * Requirements: 3.3 - Execute SQL statements
     *
     * @param sqlFilePath path to the SQL file
     * @return import result with execution status
     * @throws ImportException if execution fails
     */
    ImportResult executeSqlFile(Path sqlFilePath);
}

package io.github.sainm.dbtool.format;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SQL format handler for INSERT statement generation and SQL file parsing.
 * Requirements: 2.5 - Support SQL INSERT statements export
 * Requirements: 3.3 - Execute SQL statements for import
 */
public class SqlHandler implements FormatHandler<Map<String, Object>> {
    
    private static final String DEFAULT_TABLE_NAME = "data";
    private static final Pattern INSERT_PATTERN = Pattern.compile(
        "INSERT\\s+INTO\\s+[`\"']?([\\w]+)[`\"']?\\s*\\(([^)]+)\\)\\s*VALUES\\s*\\((.+)\\);?",
        Pattern.CASE_INSENSITIVE | Pattern.DOTALL
    );
    
    private final String tableName;
    private final boolean includeColumnNames;
    private final int batchSize;

    public SqlHandler() {
        this(DEFAULT_TABLE_NAME, true, 1);
    }

    public SqlHandler(String tableName) {
        this(tableName, true, 1);
    }

    public SqlHandler(String tableName, boolean includeColumnNames, int batchSize) {
        this.tableName = tableName != null ? tableName : DEFAULT_TABLE_NAME;
        this.includeColumnNames = includeColumnNames;
        this.batchSize = batchSize > 0 ? batchSize : 1;
    }

    @Override
    public void write(List<Map<String, Object>> records, OutputStream output) {
        if (records == null || records.isEmpty()) {
            return;
        }
        writeStreaming(records.iterator(), output);
    }

    @Override
    public List<Map<String, Object>> read(InputStream input) {
        List<Map<String, Object>> records = new ArrayList<>();
        Iterator<Map<String, Object>> iterator = readStreaming(input);
        while (iterator.hasNext()) {
            records.add(iterator.next());
        }
        return records;
    }

    @Override
    public void writeStreaming(Iterator<Map<String, Object>> records, OutputStream output) {
        try (BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(output, StandardCharsets.UTF_8))) {
            
            List<String> columns = null;
            List<Map<String, Object>> batch = new ArrayList<>();
            
            while (records.hasNext()) {
                Map<String, Object> record = records.next();
                
                if (columns == null) {
                    columns = new ArrayList<>(record.keySet());
                }
                
                batch.add(record);
                
                if (batch.size() >= batchSize) {
                    writeBatch(writer, columns, batch);
                    batch.clear();
                }
            }
            
            // Write remaining records
            if (!batch.isEmpty()) {
                writeBatch(writer, columns, batch);
            }
            
            writer.flush();
        } catch (IOException e) {
            throw new FormatException("Failed to write SQL data", FormatType.SQL, "write", e);
        }
    }

    private void writeBatch(BufferedWriter writer, List<String> columns, 
                           List<Map<String, Object>> batch) throws IOException {
        if (batch.isEmpty()) {
            return;
        }
        
        StringBuilder sb = new StringBuilder();
        sb.append("INSERT INTO ").append(escapeIdentifier(tableName));
        
        if (includeColumnNames) {
            sb.append(" (");
            for (int i = 0; i < columns.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(escapeIdentifier(columns.get(i)));
            }
            sb.append(")");
        }
        
        sb.append(" VALUES ");
        
        for (int rowIdx = 0; rowIdx < batch.size(); rowIdx++) {
            if (rowIdx > 0) sb.append(", ");
            
            Map<String, Object> record = batch.get(rowIdx);
            sb.append("(");
            
            for (int colIdx = 0; colIdx < columns.size(); colIdx++) {
                if (colIdx > 0) sb.append(", ");
                Object value = record.get(columns.get(colIdx));
                sb.append(formatValue(value));
            }
            
            sb.append(")");
        }
        
        sb.append(";\n");
        writer.write(sb.toString());
    }

    @Override
    public Iterator<Map<String, Object>> readStreaming(InputStream input) {
        return new SqlIterator(input);
    }

    @Override
    public FormatType getFormatType() {
        return FormatType.SQL;
    }

    @Override
    public String getFileExtension() {
        return FormatType.SQL.getExtension();
    }

    /**
     * Generate a single INSERT statement for a record.
     */
    public String generateInsert(Map<String, Object> record) {
        if (record == null || record.isEmpty()) {
            return "";
        }
        
        List<String> columns = new ArrayList<>(record.keySet());
        StringBuilder sb = new StringBuilder();
        
        sb.append("INSERT INTO ").append(escapeIdentifier(tableName));
        
        if (includeColumnNames) {
            sb.append(" (");
            for (int i = 0; i < columns.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(escapeIdentifier(columns.get(i)));
            }
            sb.append(")");
        }
        
        sb.append(" VALUES (");
        for (int i = 0; i < columns.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(formatValue(record.get(columns.get(i))));
        }
        sb.append(");");
        
        return sb.toString();
    }

    /**
     * Parse an INSERT statement into a record.
     */
    public Map<String, Object> parseInsert(String sql) {
        if (sql == null || sql.isBlank()) {
            return Collections.emptyMap();
        }
        
        Matcher matcher = INSERT_PATTERN.matcher(sql.trim());
        if (!matcher.find()) {
            return Collections.emptyMap();
        }
        
        String columnsStr = matcher.group(2);
        String valuesStr = matcher.group(3);
        
        List<String> columns = parseColumnList(columnsStr);
        List<Object> values = parseValueList(valuesStr);
        
        Map<String, Object> record = new LinkedHashMap<>();
        for (int i = 0; i < columns.size() && i < values.size(); i++) {
            record.put(columns.get(i), values.get(i));
        }
        
        return record;
    }

    /**
     * Escape a SQL identifier (table/column name).
     */
    String escapeIdentifier(String identifier) {
        if (identifier == null) {
            return "null";
        }
        // Use backticks for MySQL compatibility, can be extended for other DBs
        return "`" + identifier.replace("`", "``") + "`";
    }

    /**
     * Format a value for SQL INSERT statement.
     */
    String formatValue(Object value) {
        if (value == null) {
            return "NULL";
        }
        
        if (value instanceof Number) {
            return value.toString();
        }
        
        if (value instanceof Boolean) {
            return (Boolean) value ? "TRUE" : "FALSE";
        }
        
        if (value instanceof LocalDateTime || value instanceof LocalDate || value instanceof LocalTime) {
            return "'" + value.toString() + "'";
        }
        
        if (value instanceof byte[]) {
            return "X'" + bytesToHex((byte[]) value) + "'";
        }
        
        // String and other types - escape single quotes
        String str = value.toString();
        return "'" + str.replace("'", "''") + "'";
    }

    private String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02X", b));
        }
        return sb.toString();
    }

    private List<String> parseColumnList(String columnsStr) {
        List<String> columns = new ArrayList<>();
        String[] parts = columnsStr.split(",");
        for (String part : parts) {
            String col = part.trim()
                .replaceAll("^[`\"'\\s]+", "")
                .replaceAll("[`\"'\\s]+$", "");
            if (!col.isEmpty()) {
                columns.add(col);
            }
        }
        return columns;
    }

    private List<Object> parseValueList(String valuesStr) {
        List<Object> values = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inString = false;
        char stringChar = 0;
        
        for (int i = 0; i < valuesStr.length(); i++) {
            char c = valuesStr.charAt(i);
            
            if (inString) {
                if (c == stringChar) {
                    // Check for escaped quote
                    if (i + 1 < valuesStr.length() && valuesStr.charAt(i + 1) == stringChar) {
                        current.append(c);
                        i++;
                    } else {
                        inString = false;
                    }
                } else {
                    current.append(c);
                }
            } else {
                if (c == '\'' || c == '"') {
                    inString = true;
                    stringChar = c;
                } else if (c == ',') {
                    values.add(parseValue(current.toString().trim()));
                    current = new StringBuilder();
                } else {
                    current.append(c);
                }
            }
        }
        
        // Add last value
        String lastValue = current.toString().trim();
        if (!lastValue.isEmpty()) {
            values.add(parseValue(lastValue));
        }
        
        return values;
    }

    private Object parseValue(String valueStr) {
        if (valueStr.equalsIgnoreCase("NULL")) {
            return null;
        }
        if (valueStr.equalsIgnoreCase("TRUE")) {
            return true;
        }
        if (valueStr.equalsIgnoreCase("FALSE")) {
            return false;
        }
        
        // Try to parse as number
        try {
            if (valueStr.contains(".")) {
                return Double.parseDouble(valueStr);
            }
            return Long.parseLong(valueStr);
        } catch (NumberFormatException e) {
            // Not a number, return as string
            return valueStr;
        }
    }

    /**
     * Streaming SQL file iterator for memory-efficient reading.
     */
    private class SqlIterator implements Iterator<Map<String, Object>> {
        private final BufferedReader reader;
        private Map<String, Object> nextRecord;
        private boolean closed = false;

        SqlIterator(InputStream input) {
            this.reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
            readNextRecord();
        }

        private void readNextRecord() {
            try {
                StringBuilder statement = new StringBuilder();
                String line;
                
                while ((line = reader.readLine()) != null) {
                    line = line.trim();
                    
                    // Skip empty lines and comments
                    if (line.isEmpty() || line.startsWith("--") || line.startsWith("#")) {
                        continue;
                    }
                    
                    statement.append(line).append(" ");
                    
                    // Check if statement is complete
                    if (line.endsWith(";")) {
                        String sql = statement.toString().trim();
                        if (sql.toUpperCase().startsWith("INSERT")) {
                            nextRecord = parseInsert(sql);
                            if (!nextRecord.isEmpty()) {
                                return;
                            }
                        }
                        statement = new StringBuilder();
                    }
                }
                
                // No more records
                nextRecord = null;
                close();
            } catch (IOException e) {
                throw new FormatException("Failed to read SQL file", FormatType.SQL, "read", e);
            }
        }

        @Override
        public boolean hasNext() {
            return !closed && nextRecord != null;
        }

        @Override
        public Map<String, Object> next() {
            if (!hasNext()) {
                throw new NoSuchElementException("No more SQL records");
            }
            
            Map<String, Object> current = nextRecord;
            readNextRecord();
            return current;
        }

        private void close() {
            if (!closed) {
                closed = true;
                try {
                    reader.close();
                } catch (IOException e) {
                    // Ignore close errors
                }
            }
        }
    }

    // Builder for flexible configuration
    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String tableName = DEFAULT_TABLE_NAME;
        private boolean includeColumnNames = true;
        private int batchSize = 1;

        public Builder tableName(String tableName) {
            this.tableName = tableName;
            return this;
        }

        public Builder includeColumnNames(boolean includeColumnNames) {
            this.includeColumnNames = includeColumnNames;
            return this;
        }

        public Builder batchSize(int batchSize) {
            this.batchSize = batchSize;
            return this;
        }

        public SqlHandler build() {
            return new SqlHandler(tableName, includeColumnNames, batchSize);
        }
    }
}

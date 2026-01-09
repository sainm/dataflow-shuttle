package io.github.sainm.dbtool.format;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * CSV format handler with configurable delimiter and streaming support.
 * Requirements: 2.3 - Support CSV format with configurable delimiter
 * Requirements: 3.1 - Parse CSV files for import
 */
public class CsvHandler implements FormatHandler<Map<String, Object>> {
    
    private static final String DEFAULT_DELIMITER = ",";
    private static final String DEFAULT_QUOTE = "\"";
    private static final String DEFAULT_LINE_SEPARATOR = "\n";
    
    private final String delimiter;
    private final String quote;
    private final String lineSeparator;
    private final boolean includeHeader;

    public CsvHandler() {
        this(DEFAULT_DELIMITER, DEFAULT_QUOTE, DEFAULT_LINE_SEPARATOR, true);
    }

    public CsvHandler(String delimiter) {
        this(delimiter, DEFAULT_QUOTE, DEFAULT_LINE_SEPARATOR, true);
    }

    public CsvHandler(String delimiter, String quote, String lineSeparator, boolean includeHeader) {
        this.delimiter = delimiter != null ? delimiter : DEFAULT_DELIMITER;
        this.quote = quote != null ? quote : DEFAULT_QUOTE;
        this.lineSeparator = lineSeparator != null ? lineSeparator : DEFAULT_LINE_SEPARATOR;
        this.includeHeader = includeHeader;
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
            
            List<String> headers = null;
            boolean headerWritten = false;
            
            while (records.hasNext()) {
                Map<String, Object> record = records.next();
                
                // Write header on first record
                if (!headerWritten && includeHeader) {
                    headers = new ArrayList<>(record.keySet());
                    writer.write(formatRow(headers));
                    writer.write(lineSeparator);
                    headerWritten = true;
                }
                
                if (headers == null) {
                    headers = new ArrayList<>(record.keySet());
                }
                
                // Write data row
                List<String> values = new ArrayList<>();
                for (String header : headers) {
                    Object value = record.get(header);
                    values.add(value != null ? value.toString() : "");
                }
                writer.write(formatRow(values));
                writer.write(lineSeparator);
            }
            
            writer.flush();
        } catch (IOException e) {
            throw new FormatException("Failed to write CSV data", FormatType.CSV, "write", e);
        }
    }

    @Override
    public Iterator<Map<String, Object>> readStreaming(InputStream input) {
        return new CsvIterator(input);
    }

    @Override
    public FormatType getFormatType() {
        return FormatType.CSV;
    }

    @Override
    public String getFileExtension() {
        return FormatType.CSV.getExtension();
    }

    /**
     * Format a row of values as a CSV line.
     */
    private String formatRow(List<String> values) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                sb.append(delimiter);
            }
            sb.append(escapeValue(values.get(i)));
        }
        return sb.toString();
    }

    /**
     * Escape a value for CSV output.
     */
    private String escapeValue(String value) {
        if (value == null) {
            return "";
        }
        
        boolean needsQuoting = value.contains(delimiter) 
                || value.contains(quote) 
                || value.contains("\n") 
                || value.contains("\r");
        
        if (needsQuoting) {
            String escaped = value.replace(quote, quote + quote);
            return quote + escaped + quote;
        }
        return value;
    }

    /**
     * Parse a CSV line into values.
     */
    List<String> parseLine(String line) {
        List<String> values = new ArrayList<>();
        if (line == null || line.isEmpty()) {
            return values;
        }
        
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        char delimChar = delimiter.charAt(0);
        char quoteChar = quote.charAt(0);
        
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            
            if (inQuotes) {
                if (c == quoteChar) {
                    // Check for escaped quote
                    if (i + 1 < line.length() && line.charAt(i + 1) == quoteChar) {
                        current.append(quoteChar);
                        i++; // Skip next quote
                    } else {
                        inQuotes = false;
                    }
                } else {
                    current.append(c);
                }
            } else {
                if (c == quoteChar) {
                    inQuotes = true;
                } else if (c == delimChar) {
                    values.add(current.toString());
                    current = new StringBuilder();
                } else {
                    current.append(c);
                }
            }
        }
        values.add(current.toString());
        
        return values;
    }

    /**
     * Streaming CSV iterator for memory-efficient reading.
     */
    private class CsvIterator implements Iterator<Map<String, Object>> {
        private final BufferedReader reader;
        private List<String> headers;
        private String nextLine;
        private boolean closed = false;

        CsvIterator(InputStream input) {
            this.reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
            try {
                // Read header line
                String headerLine = reader.readLine();
                if (headerLine != null) {
                    this.headers = parseLine(headerLine);
                }
                // Pre-read first data line
                this.nextLine = reader.readLine();
            } catch (IOException e) {
                throw new FormatException("Failed to read CSV header", FormatType.CSV, "read", e);
            }
        }

        @Override
        public boolean hasNext() {
            if (closed) {
                return false;
            }
            if (nextLine == null) {
                close();
                return false;
            }
            return true;
        }

        @Override
        public Map<String, Object> next() {
            if (!hasNext()) {
                throw new NoSuchElementException("No more CSV records");
            }
            
            List<String> values = parseLine(nextLine);
            Map<String, Object> record = new LinkedHashMap<>();
            
            for (int i = 0; i < headers.size(); i++) {
                String value = i < values.size() ? values.get(i) : "";
                record.put(headers.get(i), value);
            }
            
            try {
                nextLine = reader.readLine();
            } catch (IOException e) {
                throw new FormatException("Failed to read CSV line", FormatType.CSV, "read", e);
            }
            
            return record;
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
        private String delimiter = DEFAULT_DELIMITER;
        private String quote = DEFAULT_QUOTE;
        private String lineSeparator = DEFAULT_LINE_SEPARATOR;
        private boolean includeHeader = true;

        public Builder delimiter(String delimiter) {
            this.delimiter = delimiter;
            return this;
        }

        public Builder quote(String quote) {
            this.quote = quote;
            return this;
        }

        public Builder lineSeparator(String lineSeparator) {
            this.lineSeparator = lineSeparator;
            return this;
        }

        public Builder includeHeader(boolean includeHeader) {
            this.includeHeader = includeHeader;
            return this;
        }

        public CsvHandler build() {
            return new CsvHandler(delimiter, quote, lineSeparator, includeHeader);
        }
    }
}

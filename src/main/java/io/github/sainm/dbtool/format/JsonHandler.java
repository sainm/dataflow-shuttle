package io.github.sainm.dbtool.format;

import com.fasterxml.jackson.core.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.io.*;
import java.util.*;

/**
 * JSON format handler with Jackson for array of objects read/write.
 * Requirements: 2.4 - Support JSON format (array of objects)
 * Requirements: 3.2 - Parse JSON files for import
 */
public class JsonHandler implements FormatHandler<Map<String, Object>> {
    
    private final ObjectMapper objectMapper;
    private final boolean prettyPrint;

    public JsonHandler() {
        this(false);
    }

    public JsonHandler(boolean prettyPrint) {
        this.prettyPrint = prettyPrint;
        this.objectMapper = createObjectMapper();
    }

    private ObjectMapper createObjectMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        if (prettyPrint) {
            mapper.enable(SerializationFeature.INDENT_OUTPUT);
        }
        return mapper;
    }

    @Override
    public void write(List<Map<String, Object>> records, OutputStream output) {
        try {
            objectMapper.writeValue(output, records);
        } catch (IOException e) {
            throw new FormatException("Failed to write JSON data", FormatType.JSON, "write", e);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> read(InputStream input) {
        try {
            return objectMapper.readValue(input, 
                objectMapper.getTypeFactory().constructCollectionType(List.class, Map.class));
        } catch (IOException e) {
            throw new FormatException("Failed to read JSON data", FormatType.JSON, "read", e);
        }
    }

    @Override
    public void writeStreaming(Iterator<Map<String, Object>> records, OutputStream output) {
        JsonFactory factory = objectMapper.getFactory();
        
        try (JsonGenerator generator = factory.createGenerator(output, JsonEncoding.UTF8)) {
            if (prettyPrint) {
                generator.useDefaultPrettyPrinter();
            }
            
            generator.writeStartArray();
            
            while (records.hasNext()) {
                Map<String, Object> record = records.next();
                generator.writeObject(record);
            }
            
            generator.writeEndArray();
            generator.flush();
        } catch (IOException e) {
            throw new FormatException("Failed to write JSON stream", FormatType.JSON, "write", e);
        }
    }

    @Override
    public Iterator<Map<String, Object>> readStreaming(InputStream input) {
        return new JsonIterator(input);
    }

    @Override
    public FormatType getFormatType() {
        return FormatType.JSON;
    }

    @Override
    public String getFileExtension() {
        return FormatType.JSON.getExtension();
    }

    /**
     * Streaming JSON array iterator for memory-efficient reading.
     */
    private class JsonIterator implements Iterator<Map<String, Object>> {
        private final JsonParser parser;
        private Map<String, Object> nextRecord;
        private boolean closed = false;

        @SuppressWarnings("unchecked")
        JsonIterator(InputStream input) {
            try {
                JsonFactory factory = objectMapper.getFactory();
                this.parser = factory.createParser(input);
                
                // Move to start of array
                JsonToken token = parser.nextToken();
                if (token != JsonToken.START_ARRAY) {
                    throw new FormatException("Expected JSON array", FormatType.JSON, "read");
                }
                
                // Pre-read first record
                readNextRecord();
            } catch (IOException e) {
                throw new FormatException("Failed to initialize JSON parser", FormatType.JSON, "read", e);
            }
        }

        @SuppressWarnings("unchecked")
        private void readNextRecord() {
            try {
                JsonToken token = parser.nextToken();
                if (token == JsonToken.START_OBJECT) {
                    nextRecord = objectMapper.readValue(parser, Map.class);
                } else if (token == JsonToken.END_ARRAY || token == null) {
                    nextRecord = null;
                    close();
                } else {
                    throw new FormatException("Expected JSON object in array", FormatType.JSON, "read");
                }
            } catch (IOException e) {
                throw new FormatException("Failed to read JSON record", FormatType.JSON, "read", e);
            }
        }

        @Override
        public boolean hasNext() {
            return !closed && nextRecord != null;
        }

        @Override
        public Map<String, Object> next() {
            if (!hasNext()) {
                throw new NoSuchElementException("No more JSON records");
            }
            
            Map<String, Object> current = nextRecord;
            readNextRecord();
            return current;
        }

        private void close() {
            if (!closed) {
                closed = true;
                try {
                    parser.close();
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
        private boolean prettyPrint = false;

        public Builder prettyPrint(boolean prettyPrint) {
            this.prettyPrint = prettyPrint;
            return this;
        }

        public JsonHandler build() {
            return new JsonHandler(prettyPrint);
        }
    }
}

package io.github.sainm.dbtool.export.core;

import java.io.*;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.*;

/**
 * Functional metadata store for export operations.
 * Uses Java 21 records and functional patterns.
 */
public final class MetadataStore {

    private static final DateTimeFormatter TIMESTAMP_FORMAT = 
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private final Path metadataPath;

    public MetadataStore(Path metadataPath) {
        this.metadataPath = metadataPath;
    }

    // ==================== Metadata Record ====================

    /**
     * Export metadata record with builder support.
     */
    public record ExportMeta(
        String tableName,
        String timestampColumn,
        LocalDateTime lastExportTime,
        long rowCount,
        String checksum,
        String outputFile,
        Map<String, String> customFields
    ) {
        public ExportMeta {
            customFields = customFields != null ? Map.copyOf(customFields) : Map.of();
        }

        /**
         * Creates a builder from this metadata.
         */
        public Builder toBuilder() {
            return new Builder()
                .tableName(tableName)
                .timestampColumn(timestampColumn)
                .lastExportTime(lastExportTime)
                .rowCount(rowCount)
                .checksum(checksum)
                .outputFile(outputFile)
                .customFields(new HashMap<>(customFields));
        }

        /**
         * Transforms this metadata using a function.
         */
        public ExportMeta transform(UnaryOperator<Builder> transformer) {
            return transformer.apply(toBuilder()).build();
        }

        public static Builder builder() {
            return new Builder();
        }

        public static class Builder {
            private String tableName;
            private String timestampColumn;
            private LocalDateTime lastExportTime;
            private long rowCount;
            private String checksum;
            private String outputFile;
            private Map<String, String> customFields = new HashMap<>();

            public Builder tableName(String tableName) {
                this.tableName = tableName;
                return this;
            }

            public Builder timestampColumn(String timestampColumn) {
                this.timestampColumn = timestampColumn;
                return this;
            }

            public Builder lastExportTime(LocalDateTime lastExportTime) {
                this.lastExportTime = lastExportTime;
                return this;
            }

            public Builder rowCount(long rowCount) {
                this.rowCount = rowCount;
                return this;
            }

            public Builder checksum(String checksum) {
                this.checksum = checksum;
                return this;
            }

            public Builder outputFile(String outputFile) {
                this.outputFile = outputFile;
                return this;
            }

            public Builder customFields(Map<String, String> customFields) {
                this.customFields = customFields != null ? new HashMap<>(customFields) : new HashMap<>();
                return this;
            }

            public Builder addCustomField(String key, String value) {
                this.customFields.put(key, value);
                return this;
            }

            public ExportMeta build() {
                return new ExportMeta(
                    tableName, timestampColumn, lastExportTime,
                    rowCount, checksum, outputFile, customFields
                );
            }
        }
    }

    // ==================== Store Operations ====================

    /**
     * Saves metadata for a table.
     */
    public void save(ExportMeta metadata) throws IOException {
        Objects.requireNonNull(metadata.tableName(), "Table name required");
        
        Properties props = loadOrCreateProperties();
        serializeMetadata(props, metadata);
        saveProperties(props);
    }

    /**
     * Loads metadata for a table.
     */
    public Optional<ExportMeta> load(String tableName) {
        try {
            Properties props = loadProperties();
            return deserializeMetadata(props, tableName);
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    /**
     * Checks if metadata exists for a table.
     */
    public boolean exists(String tableName) {
        return load(tableName).isPresent();
    }

    /**
     * Deletes metadata for a table.
     */
    public void delete(String tableName) throws IOException {
        Properties props = loadOrCreateProperties();
        removeMetadata(props, tableName);
        saveProperties(props);
    }

    /**
     * Lists all tables with metadata.
     */
    public List<String> listTables() throws IOException {
        Properties props = loadOrCreateProperties();
        return props.stringPropertyNames().stream()
            .filter(k -> k.endsWith(".lastExportTime"))
            .map(k -> k.substring(0, k.length() - ".lastExportTime".length()))
            .distinct()
            .toList();
    }

    /**
     * Updates metadata using a transformation function.
     */
    public void update(String tableName, UnaryOperator<ExportMeta.Builder> transformer) 
            throws IOException {
        ExportMeta existing = load(tableName)
            .orElseThrow(() -> new IllegalArgumentException("No metadata for: " + tableName));
        ExportMeta updated = existing.transform(transformer);
        save(updated);
    }

    /**
     * Gets the last export time for a table.
     */
    public Optional<LocalDateTime> getLastExportTime(String tableName) {
        return load(tableName).map(ExportMeta::lastExportTime);
    }

    /**
     * Finds all metadata matching a predicate.
     */
    public List<ExportMeta> findAll(Predicate<ExportMeta> predicate) throws IOException {
        return listTables().stream()
            .map(this::load)
            .flatMap(Optional::stream)
            .filter(predicate)
            .toList();
    }

    // ==================== Serialization ====================

    private void serializeMetadata(Properties props, ExportMeta meta) {
        String prefix = meta.tableName() + ".";
        
        setIfNotNull(props, prefix + "timestampColumn", meta.timestampColumn());
        props.setProperty(prefix + "lastExportTime", 
            meta.lastExportTime().format(TIMESTAMP_FORMAT));
        props.setProperty(prefix + "rowCount", String.valueOf(meta.rowCount()));
        setIfNotNull(props, prefix + "checksum", meta.checksum());
        setIfNotNull(props, prefix + "outputFile", meta.outputFile());
        
        // Serialize custom fields
        meta.customFields().forEach((k, v) -> 
            props.setProperty(prefix + "custom." + k, v));
    }

    private Optional<ExportMeta> deserializeMetadata(Properties props, String tableName) {
        String prefix = tableName + ".";
        String lastExportStr = props.getProperty(prefix + "lastExportTime");
        
        if (lastExportStr == null || lastExportStr.isEmpty()) {
            return Optional.empty();
        }

        // Deserialize custom fields
        Map<String, String> customFields = new HashMap<>();
        String customPrefix = prefix + "custom.";
        props.stringPropertyNames().stream()
            .filter(k -> k.startsWith(customPrefix))
            .forEach(k -> customFields.put(
                k.substring(customPrefix.length()), 
                props.getProperty(k)));

        return Optional.of(new ExportMeta(
            tableName,
            getOrNull(props, prefix + "timestampColumn"),
            LocalDateTime.parse(lastExportStr, TIMESTAMP_FORMAT),
            Long.parseLong(props.getProperty(prefix + "rowCount", "0")),
            getOrNull(props, prefix + "checksum"),
            getOrNull(props, prefix + "outputFile"),
            customFields
        ));
    }

    private void removeMetadata(Properties props, String tableName) {
        String prefix = tableName + ".";
        props.stringPropertyNames().stream()
            .filter(k -> k.startsWith(prefix))
            .toList()
            .forEach(props::remove);
    }

    // ==================== Properties I/O ====================

    private Properties loadOrCreateProperties() throws IOException {
        if (!Files.exists(metadataPath)) {
            return new Properties();
        }
        return loadProperties();
    }

    private Properties loadProperties() throws IOException {
        Properties props = new Properties();
        if (Files.exists(metadataPath)) {
            try (InputStream in = Files.newInputStream(metadataPath)) {
                props.load(in);
            }
        }
        return props;
    }

    private void saveProperties(Properties props) throws IOException {
        Files.createDirectories(metadataPath.getParent());
        try (OutputStream out = Files.newOutputStream(metadataPath)) {
            props.store(out, "Export metadata - Generated by DB Tool");
        }
    }

    private void setIfNotNull(Properties props, String key, String value) {
        if (value != null && !value.isEmpty()) {
            props.setProperty(key, value);
        }
    }

    private String getOrNull(Properties props, String key) {
        String value = props.getProperty(key);
        return (value != null && !value.isEmpty()) ? value : null;
    }

    // ==================== Factory Methods ====================

    /**
     * Creates a metadata store at the default location relative to output path.
     */
    public static MetadataStore forOutputPath(Path outputPath) {
        return new MetadataStore(outputPath.getParent().resolve(".export-metadata"));
    }

    /**
     * Creates a metadata store at a specific path.
     */
    public static MetadataStore at(Path path) {
        return new MetadataStore(path);
    }
}

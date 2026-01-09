package io.github.sainm.dbtool.export.core;

import java.io.*;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Repository for persisting and loading export states.
 * Uses Strategy pattern for serialization and functional approach.
 */
public final class StateRepository {

    private static final DateTimeFormatter TIMESTAMP_FORMAT = 
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    private static final String STATE_EXTENSION = ".state";

    private final Path stateDir;
    private final StateSerializer serializer;

    public StateRepository(Path stateDir) {
        this(stateDir, new PropertiesStateSerializer());
    }

    public StateRepository(Path stateDir, StateSerializer serializer) {
        this.stateDir = stateDir;
        this.serializer = serializer;
    }

    /**
     * Saves an export state.
     */
    public void save(ExportState state) throws IOException {
        Files.createDirectories(stateDir);
        Path statePath = getStatePath(state.operationId());
        serializer.serialize(state, statePath);
    }

    /**
     * Loads an export state by operation ID.
     */
    public Optional<ExportState> load(String operationId) {
        Path statePath = getStatePath(operationId);
        if (!Files.exists(statePath)) {
            return Optional.empty();
        }
        try {
            return Optional.of(serializer.deserialize(statePath));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    /**
     * Checks if a state exists.
     */
    public boolean exists(String operationId) {
        return Files.exists(getStatePath(operationId));
    }

    /**
     * Deletes a state.
     */
    public void delete(String operationId) throws IOException {
        Files.deleteIfExists(getStatePath(operationId));
    }

    /**
     * Lists all resumable operations.
     */
    public List<String> listResumable() throws IOException {
        if (!Files.exists(stateDir)) {
            return Collections.emptyList();
        }
        try (Stream<Path> paths = Files.list(stateDir)) {
            return paths
                .filter(p -> p.toString().endsWith(STATE_EXTENSION))
                .map(this::extractOperationId)
                .flatMap(Optional::stream)
                .filter(this::isResumable)
                .toList();
        }
    }

    /**
     * Finds states matching a predicate.
     */
    public List<ExportState> findAll(java.util.function.Predicate<ExportState> predicate) 
            throws IOException {
        if (!Files.exists(stateDir)) {
            return Collections.emptyList();
        }
        try (Stream<Path> paths = Files.list(stateDir)) {
            return paths
                .filter(p -> p.toString().endsWith(STATE_EXTENSION))
                .map(this::loadFromPath)
                .flatMap(Optional::stream)
                .filter(predicate)
                .toList();
        }
    }

    private Path getStatePath(String operationId) {
        return stateDir.resolve(operationId + STATE_EXTENSION);
    }

    private Optional<String> extractOperationId(Path path) {
        String filename = path.getFileName().toString();
        if (filename.endsWith(STATE_EXTENSION)) {
            return Optional.of(filename.substring(0, filename.length() - STATE_EXTENSION.length()));
        }
        return Optional.empty();
    }

    private boolean isResumable(String operationId) {
        return load(operationId).map(ExportState::canResume).orElse(false);
    }

    private Optional<ExportState> loadFromPath(Path path) {
        try {
            return Optional.of(serializer.deserialize(path));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    // ==================== Serializer Strategy ====================

    /**
     * Strategy interface for state serialization.
     */
    public interface StateSerializer {
        void serialize(ExportState state, Path path) throws IOException;
        ExportState deserialize(Path path) throws IOException;
    }

    /**
     * Properties-based serializer implementation.
     */
    public static class PropertiesStateSerializer implements StateSerializer {

        @Override
        public void serialize(ExportState state, Path path) throws IOException {
            Properties props = stateToProperties(state);
            try (OutputStream out = Files.newOutputStream(path)) {
                props.store(out, "Export state: " + state.operationId());
            }
        }

        @Override
        public ExportState deserialize(Path path) throws IOException {
            Properties props = new Properties();
            try (InputStream in = Files.newInputStream(path)) {
                props.load(in);
            }
            return propertiesToState(props);
        }

        private Properties stateToProperties(ExportState state) {
            Properties props = new Properties();
            props.setProperty("operationId", state.operationId());
            props.setProperty("tableName", state.tableName());
            props.setProperty("timestamp", state.timestamp().format(TIMESTAMP_FORMAT));

            // Use pattern matching to serialize state-specific fields
            switch (state) {
                case ExportState.NotStarted ns -> 
                    props.setProperty("status", "NOT_STARTED");

                case ExportState.InProgress s -> {
                    props.setProperty("status", "IN_PROGRESS");
                    props.setProperty("processedRows", String.valueOf(s.processedRows()));
                    props.setProperty("totalRows", String.valueOf(s.totalRows()));
                    setIfNotNull(props, "lastProcessedKey", s.lastProcessedKey());
                    setIfNotNull(props, "outputPath", s.outputPath() != null ? s.outputPath().toString() : null);
                    serializeMetadata(props, s.metadata());
                }

                case ExportState.Paused s -> {
                    props.setProperty("status", "PAUSED");
                    props.setProperty("processedRows", String.valueOf(s.processedRows()));
                    props.setProperty("totalRows", String.valueOf(s.totalRows()));
                    setIfNotNull(props, "lastProcessedKey", s.lastProcessedKey());
                    setIfNotNull(props, "outputPath", s.outputPath() != null ? s.outputPath().toString() : null);
                    serializeMetadata(props, s.metadata());
                }

                case ExportState.Completed s -> {
                    props.setProperty("status", "COMPLETED");
                    props.setProperty("totalRows", String.valueOf(s.totalRows()));
                    setIfNotNull(props, "outputPath", s.outputPath() != null ? s.outputPath().toString() : null);
                    setIfNotNull(props, "checksum", s.checksum());
                    props.setProperty("duration", String.valueOf(s.duration().toMillis()));
                }

                case ExportState.Failed s -> {
                    props.setProperty("status", "FAILED");
                    props.setProperty("processedRows", String.valueOf(s.processedRows()));
                    props.setProperty("totalRows", String.valueOf(s.totalRows()));
                    setIfNotNull(props, "lastProcessedKey", s.lastProcessedKey());
                    setIfNotNull(props, "outputPath", s.outputPath() != null ? s.outputPath().toString() : null);
                    setIfNotNull(props, "errorMessage", s.errorMessage());
                }
            }
            return props;
        }

        private ExportState propertiesToState(Properties props) {
            String operationId = props.getProperty("operationId");
            String tableName = props.getProperty("tableName");
            LocalDateTime timestamp = LocalDateTime.parse(
                props.getProperty("timestamp"), TIMESTAMP_FORMAT);
            String status = props.getProperty("status");

            return switch (status) {
                case "NOT_STARTED" -> new ExportState.NotStarted(operationId, tableName, timestamp);

                case "IN_PROGRESS" -> new ExportState.InProgress(
                    operationId, tableName, timestamp,
                    Long.parseLong(props.getProperty("processedRows", "0")),
                    Long.parseLong(props.getProperty("totalRows", "0")),
                    props.getProperty("lastProcessedKey"),
                    getPath(props, "outputPath"),
                    deserializeMetadata(props)
                );

                case "PAUSED" -> new ExportState.Paused(
                    operationId, tableName, timestamp,
                    Long.parseLong(props.getProperty("processedRows", "0")),
                    Long.parseLong(props.getProperty("totalRows", "0")),
                    props.getProperty("lastProcessedKey"),
                    getPath(props, "outputPath"),
                    deserializeMetadata(props)
                );

                case "COMPLETED" -> new ExportState.Completed(
                    operationId, tableName, timestamp,
                    Long.parseLong(props.getProperty("totalRows", "0")),
                    getPath(props, "outputPath"),
                    props.getProperty("checksum"),
                    java.time.Duration.ofMillis(Long.parseLong(props.getProperty("duration", "0")))
                );

                case "FAILED" -> new ExportState.Failed(
                    operationId, tableName, timestamp,
                    Long.parseLong(props.getProperty("processedRows", "0")),
                    Long.parseLong(props.getProperty("totalRows", "0")),
                    props.getProperty("lastProcessedKey"),
                    getPath(props, "outputPath"),
                    props.getProperty("errorMessage"),
                    Optional.empty()
                );

                default -> throw new IllegalStateException("Unknown status: " + status);
            };
        }

        private void setIfNotNull(Properties props, String key, String value) {
            if (value != null && !value.isEmpty()) {
                props.setProperty(key, value);
            }
        }

        private Path getPath(Properties props, String key) {
            String value = props.getProperty(key);
            return value != null && !value.isEmpty() ? Path.of(value) : null;
        }

        private void serializeMetadata(Properties props, Map<String, String> metadata) {
            if (metadata != null) {
                metadata.forEach((k, v) -> props.setProperty("meta." + k, v));
            }
        }

        private Map<String, String> deserializeMetadata(Properties props) {
            Map<String, String> metadata = new HashMap<>();
            props.stringPropertyNames().stream()
                .filter(k -> k.startsWith("meta."))
                .forEach(k -> metadata.put(k.substring(5), props.getProperty(k)));
            return metadata.isEmpty() ? null : metadata;
        }
    }
}

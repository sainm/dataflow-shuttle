package io.github.sainm.dbtool.export.core;

import java.io.OutputStream;
import java.security.MessageDigest;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.*;
import java.util.function.*;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Functional utilities for export operations.
 * Uses Java 21 features and functional programming patterns.
 */
public final class ExportFunctions {

    private ExportFunctions() {}

    // ==================== Row Extraction Functions ====================

    /**
     * Creates a row extractor function from ResultSet.
     */
    public static Function<ResultSet, Map<String, Object>> rowExtractor(List<String> columns) {
        return rs -> {
            try {
                Map<String, Object> row = new LinkedHashMap<>();
                for (String column : columns) {
                    row.put(column, rs.getObject(column));
                }
                return row;
            } catch (SQLException e) {
                throw new ExportOperationException("Failed to extract row", e);
            }
        };
    }

    /**
     * Creates a column name extractor from ResultSetMetaData.
     */
    public static Function<ResultSetMetaData, List<String>> columnExtractor(Set<String> excludeColumns) {
        return metaData -> {
            try {
                int columnCount = metaData.getColumnCount();
                return IntStream.rangeClosed(1, columnCount)
                    .mapToObj(i -> {
                        try {
                            return metaData.getColumnName(i);
                        } catch (SQLException e) {
                            throw new ExportOperationException("Failed to get column name", e);
                        }
                    })
                    .filter(name -> !excludeColumns.contains(name.toLowerCase()))
                    .toList();
            } catch (Exception e) {
                throw new ExportOperationException("Failed to extract columns", e);
            }
        };
    }

    // ==================== Transformation Functions ====================

    /**
     * Creates a column mapping transformer.
     */
    public static UnaryOperator<Map<String, Object>> columnMapper(Map<String, String> mapping) {
        if (mapping == null || mapping.isEmpty()) {
            return UnaryOperator.identity();
        }
        return row -> row.entrySet().stream()
            .collect(Collectors.toMap(
                e -> mapping.getOrDefault(e.getKey(), e.getKey()),
                Map.Entry::getValue,
                (v1, v2) -> v1,
                LinkedHashMap::new
            ));
    }

    /**
     * Creates a data masking transformer.
     */
    public static UnaryOperator<Map<String, Object>> dataMasker(
            List<String> maskColumns, 
            Function<Object, Object> maskFunction) {
        if (maskColumns == null || maskColumns.isEmpty()) {
            return UnaryOperator.identity();
        }
        Set<String> maskSet = new HashSet<>(maskColumns);
        return row -> {
            Map<String, Object> result = new LinkedHashMap<>(row);
            maskSet.forEach(col -> {
                if (result.containsKey(col)) {
                    result.put(col, maskFunction.apply(result.get(col)));
                }
            });
            return result;
        };
    }

    /**
     * Composes multiple row transformers.
     */
    @SafeVarargs
    public static UnaryOperator<Map<String, Object>> compose(
            UnaryOperator<Map<String, Object>>... transformers) {
        return Arrays.stream(transformers)
            .reduce(UnaryOperator.identity(), (f, g) -> row -> g.apply(f.apply(row)));
    }

    // ==================== Checksum Functions ====================

    /**
     * Creates a checksum updater function.
     */
    public static Consumer<Map<String, Object>> checksumUpdater(MessageDigest digest) {
        return row -> digest.update(row.toString().getBytes());
    }

    /**
     * Converts bytes to hex string.
     */
    public static Function<byte[], String> bytesToHex() {
        return bytes -> {
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        };
    }

    // ==================== Batch Processing Functions ====================

    /**
     * Creates a batch processor that accumulates rows and flushes when batch size is reached.
     */
    public static BatchProcessor<Map<String, Object>> batchProcessor(
            int batchSize,
            BiConsumer<List<Map<String, Object>>, OutputStream> flushAction) {
        return new BatchProcessor<>(batchSize, flushAction);
    }

    /**
     * Batch processor class with functional flush behavior.
     */
    public static class BatchProcessor<T> {
        private final List<T> batch;
        private final int batchSize;
        private final BiConsumer<List<T>, OutputStream> flushAction;

        public BatchProcessor(int batchSize, BiConsumer<List<T>, OutputStream> flushAction) {
            this.batch = new ArrayList<>(batchSize);
            this.batchSize = batchSize;
            this.flushAction = flushAction;
        }

        public void add(T item, OutputStream out) {
            batch.add(item);
            if (batch.size() >= batchSize) {
                flush(out);
            }
        }

        public void flush(OutputStream out) {
            if (!batch.isEmpty()) {
                flushAction.accept(new ArrayList<>(batch), out);
                batch.clear();
            }
        }

        public int size() {
            return batch.size();
        }
    }

    // ==================== Query Building Functions ====================

    /**
     * Creates an incremental query builder.
     */
    public static Function<IncrementalQueryParams, String> incrementalQueryBuilder() {
        return params -> {
            StringBuilder sql = new StringBuilder("SELECT * FROM ")
                .append(params.tableName())
                .append(" WHERE ")
                .append(params.timestampColumn())
                .append(" > '")
                .append(params.since().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")))
                .append("'");

            if (params.whereClause() != null && !params.whereClause().isBlank()) {
                sql.append(" AND (").append(params.whereClause()).append(")");
            }

            sql.append(" ORDER BY ").append(params.timestampColumn());
            return sql.toString();
        };
    }

    /**
     * Creates a resumable query builder.
     */
    public static Function<ResumableQueryParams, String> resumableQueryBuilder() {
        return params -> {
            StringBuilder sql = new StringBuilder("SELECT * FROM ").append(params.tableName());
            List<String> conditions = new ArrayList<>();

            if (params.lastProcessedKey() != null) {
                conditions.add(params.primaryKey() + " > '" + params.lastProcessedKey() + "'");
            }

            if (params.whereClause() != null && !params.whereClause().isBlank()) {
                conditions.add("(" + params.whereClause() + ")");
            }

            if (!conditions.isEmpty()) {
                sql.append(" WHERE ").append(String.join(" AND ", conditions));
            }

            sql.append(" ORDER BY ").append(params.primaryKey());
            return sql.toString();
        };
    }

    // ==================== Query Parameter Records ====================

    public record IncrementalQueryParams(
        String tableName,
        String timestampColumn,
        java.time.LocalDateTime since,
        String whereClause
    ) {}

    public record ResumableQueryParams(
        String tableName,
        String primaryKey,
        String lastProcessedKey,
        String whereClause
    ) {}

    // ==================== Exception ====================

    public static class ExportOperationException extends RuntimeException {
        public ExportOperationException(String message) {
            super(message);
        }

        public ExportOperationException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}

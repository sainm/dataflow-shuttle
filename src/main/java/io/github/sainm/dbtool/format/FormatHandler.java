package io.github.sainm.dbtool.format;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Generic interface for handling different data formats (CSV, JSON, SQL).
 * Requirements: 2.3 - Support CSV format
 * Requirements: 2.4 - Support JSON format
 * Requirements: 2.5 - Support SQL INSERT statements
 *
 * @param <T> the type of records handled by this format handler
 */
public interface FormatHandler<T> {
    
    /**
     * Write records to an output stream.
     *
     * @param records the records to write
     * @param output the output stream to write to
     * @throws FormatException if writing fails
     */
    void write(List<T> records, OutputStream output);
    
    /**
     * Read records from an input stream.
     *
     * @param input the input stream to read from
     * @return list of records read from the stream
     * @throws FormatException if reading fails
     */
    List<T> read(InputStream input);
    
    /**
     * Write records in streaming mode for large datasets.
     * Requirements: 2.6 - Use batch processing to avoid memory issues
     *
     * @param records iterator over records to write
     * @param output the output stream to write to
     * @throws FormatException if writing fails
     */
    void writeStreaming(Iterator<T> records, OutputStream output);
    
    /**
     * Read records in streaming mode for large datasets.
     *
     * @param input the input stream to read from
     * @return iterator over records for lazy reading
     * @throws FormatException if reading fails
     */
    Iterator<T> readStreaming(InputStream input);
    
    /**
     * Get the format type handled by this handler.
     *
     * @return the format type
     */
    FormatType getFormatType();
    
    /**
     * Get the default file extension for this format.
     *
     * @return file extension (e.g., ".csv", ".json", ".sql")
     */
    String getFileExtension();
}

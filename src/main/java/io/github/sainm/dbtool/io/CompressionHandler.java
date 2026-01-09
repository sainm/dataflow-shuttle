package io.github.sainm.dbtool.io;

import java.io.*;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Handler for GZIP compression and decompression of data.
 */
public class CompressionHandler {
    
    private static final int BUFFER_SIZE = 8192;
    
    /**
     * Compresses data using GZIP.
     *
     * @param data the data to compress
     * @return compressed data
     * @throws IOException if compression fails
     */
    public byte[] compress(byte[] data) throws IOException {
        if (data == null || data.length == 0) {
            return data;
        }
        
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             GZIPOutputStream gzos = new GZIPOutputStream(baos)) {
            gzos.write(data);
            gzos.finish();
            return baos.toByteArray();
        }
    }
    
    /**
     * Decompresses GZIP data.
     *
     * @param compressedData the compressed data
     * @return decompressed data
     * @throws IOException if decompression fails
     */
    public byte[] decompress(byte[] compressedData) throws IOException {
        if (compressedData == null || compressedData.length == 0) {
            return compressedData;
        }
        
        try (ByteArrayInputStream bais = new ByteArrayInputStream(compressedData);
             GZIPInputStream gzis = new GZIPInputStream(bais);
             ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            
            byte[] buffer = new byte[BUFFER_SIZE];
            int len;
            while ((len = gzis.read(buffer)) != -1) {
                baos.write(buffer, 0, len);
            }
            return baos.toByteArray();
        }
    }
    
    /**
     * Compresses data from input stream to output stream.
     *
     * @param input  the input stream
     * @param output the output stream
     * @throws IOException if compression fails
     */
    public void compress(InputStream input, OutputStream output) throws IOException {
        try (GZIPOutputStream gzos = new GZIPOutputStream(output)) {
            byte[] buffer = new byte[BUFFER_SIZE];
            int len;
            while ((len = input.read(buffer)) != -1) {
                gzos.write(buffer, 0, len);
            }
            gzos.finish();
        }
    }
    
    /**
     * Decompresses data from input stream to output stream.
     *
     * @param input  the compressed input stream
     * @param output the output stream
     * @throws IOException if decompression fails
     */
    public void decompress(InputStream input, OutputStream output) throws IOException {
        try (GZIPInputStream gzis = new GZIPInputStream(input)) {
            byte[] buffer = new byte[BUFFER_SIZE];
            int len;
            while ((len = gzis.read(buffer)) != -1) {
                output.write(buffer, 0, len);
            }
        }
    }
    
    /**
     * Creates a compressing output stream wrapper.
     *
     * @param output the underlying output stream
     * @return a GZIP compressing output stream
     * @throws IOException if stream creation fails
     */
    public OutputStream createCompressingStream(OutputStream output) throws IOException {
        return new GZIPOutputStream(output);
    }
    
    /**
     * Creates a decompressing input stream wrapper.
     *
     * @param input the compressed input stream
     * @return a GZIP decompressing input stream
     * @throws IOException if stream creation fails
     */
    public InputStream createDecompressingStream(InputStream input) throws IOException {
        return new GZIPInputStream(input);
    }
    
    /**
     * Checks if data appears to be GZIP compressed.
     *
     * @param data the data to check
     * @return true if data has GZIP magic bytes
     */
    public boolean isCompressed(byte[] data) {
        if (data == null || data.length < 2) {
            return false;
        }
        // GZIP magic number: 0x1f 0x8b
        return (data[0] == (byte) 0x1f) && (data[1] == (byte) 0x8b);
    }
    
    /**
     * Checks if input stream appears to be GZIP compressed.
     * Note: This method reads the first 2 bytes and resets the stream.
     *
     * @param input the input stream (must support mark/reset)
     * @return true if stream has GZIP magic bytes
     * @throws IOException if reading fails
     */
    public boolean isCompressed(InputStream input) throws IOException {
        if (!input.markSupported()) {
            throw new IOException("Input stream must support mark/reset");
        }
        
        input.mark(2);
        int b1 = input.read();
        int b2 = input.read();
        input.reset();
        
        return (b1 == 0x1f) && (b2 == 0x8b);
    }
}

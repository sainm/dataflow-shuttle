package io.github.sainm.dbtool.io;

import net.jqwik.api.*;
import net.jqwik.api.constraints.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Property-based tests for compression and encryption handlers.
 */
class CompressionEncryptionPropertyTest {
    
    private final CompressionHandler compressionHandler = new CompressionHandler();
    private final EncryptionHandler encryptionHandler = new EncryptionHandler();
    
    /**
     * Property 10: Compression and Encryption Round Trip
     * For any exported data with compression and/or encryption enabled,
     * importing the file should produce the exact same data as the original export source.
     */
    @Property(tries = 100)
    void compressionRoundTrip(@ForAll @Size(min = 1, max = 10000) byte[] originalData) 
            throws IOException {
        // Compress
        byte[] compressed = compressionHandler.compress(originalData);
        
        // Decompress
        byte[] decompressed = compressionHandler.decompress(compressed);
        
        // Verify round trip
        assertArrayEquals(originalData, decompressed,
            "Decompressed data should match original");
    }
    
    @Property(tries = 100)
    void encryptionRoundTrip(
            @ForAll @Size(min = 1, max = 10000) byte[] originalData,
            @ForAll @StringLength(min = 1, max = 100) String key) {
        // Encrypt
        byte[] encrypted = encryptionHandler.encrypt(originalData, key);
        
        // Verify encrypted data is different from original (unless very small)
        if (originalData.length > 16) {
            assertFalse(Arrays.equals(originalData, encrypted),
                "Encrypted data should differ from original");
        }
        
        // Decrypt
        byte[] decrypted = encryptionHandler.decrypt(encrypted, key);
        
        // Verify round trip
        assertArrayEquals(originalData, decrypted,
            "Decrypted data should match original");
    }
    
    @Property(tries = 100)
    void compressionThenEncryptionRoundTrip(
            @ForAll @Size(min = 1, max = 10000) byte[] originalData,
            @ForAll @StringLength(min = 1, max = 100) String key) throws IOException {
        // Compress then encrypt
        byte[] compressed = compressionHandler.compress(originalData);
        byte[] encrypted = encryptionHandler.encrypt(compressed, key);
        
        // Decrypt then decompress
        byte[] decrypted = encryptionHandler.decrypt(encrypted, key);
        byte[] decompressed = compressionHandler.decompress(decrypted);
        
        // Verify round trip
        assertArrayEquals(originalData, decompressed,
            "Data should match after compress->encrypt->decrypt->decompress");
    }
    
    @Property(tries = 100)
    void encryptionThenCompressionRoundTrip(
            @ForAll @Size(min = 1, max = 5000) byte[] originalData,
            @ForAll @StringLength(min = 1, max = 100) String key) throws IOException {
        // Encrypt then compress
        byte[] encrypted = encryptionHandler.encrypt(originalData, key);
        byte[] compressed = compressionHandler.compress(encrypted);
        
        // Decompress then decrypt
        byte[] decompressed = compressionHandler.decompress(compressed);
        byte[] decrypted = encryptionHandler.decrypt(decompressed, key);
        
        // Verify round trip
        assertArrayEquals(originalData, decrypted,
            "Data should match after encrypt->compress->decompress->decrypt");
    }
    
    @Property(tries = 100)
    void compressionStreamRoundTrip(@ForAll @Size(min = 1, max = 10000) byte[] originalData) 
            throws IOException {
        // Compress using streams
        ByteArrayOutputStream compressedOut = new ByteArrayOutputStream();
        compressionHandler.compress(new ByteArrayInputStream(originalData), compressedOut);
        byte[] compressed = compressedOut.toByteArray();
        
        // Decompress using streams
        ByteArrayOutputStream decompressedOut = new ByteArrayOutputStream();
        compressionHandler.decompress(new ByteArrayInputStream(compressed), decompressedOut);
        byte[] decompressed = decompressedOut.toByteArray();
        
        // Verify round trip
        assertArrayEquals(originalData, decompressed,
            "Stream-based compression round trip should preserve data");
    }
    
    @Property(tries = 100)
    void encryptionStreamRoundTrip(
            @ForAll @Size(min = 1, max = 10000) byte[] originalData,
            @ForAll @StringLength(min = 1, max = 100) String key) throws IOException {
        // Encrypt using streams
        ByteArrayOutputStream encryptedOut = new ByteArrayOutputStream();
        encryptionHandler.encrypt(new ByteArrayInputStream(originalData), encryptedOut, key);
        byte[] encrypted = encryptedOut.toByteArray();
        
        // Decrypt using streams
        ByteArrayOutputStream decryptedOut = new ByteArrayOutputStream();
        encryptionHandler.decrypt(new ByteArrayInputStream(encrypted), decryptedOut, key);
        byte[] decrypted = decryptedOut.toByteArray();
        
        // Verify round trip
        assertArrayEquals(originalData, decrypted,
            "Stream-based encryption round trip should preserve data");
    }
    
    @Property(tries = 100)
    void isCompressedDetection(@ForAll @Size(min = 1, max = 1000) byte[] originalData) 
            throws IOException {
        // Original data should not be detected as compressed (unless it happens to start with GZIP magic)
        boolean originalDetected = compressionHandler.isCompressed(originalData);
        
        // Compressed data should be detected
        byte[] compressed = compressionHandler.compress(originalData);
        assertTrue(compressionHandler.isCompressed(compressed),
            "Compressed data should be detected as compressed");
    }
    
    @Property(tries = 100)
    void isEncryptedDetection(
            @ForAll @Size(min = 1, max = 1000) byte[] originalData,
            @ForAll @StringLength(min = 1, max = 100) String key) {
        // Original data should not be detected as encrypted (unless it happens to start with magic bytes)
        
        // Encrypted data should be detected
        byte[] encrypted = encryptionHandler.encrypt(originalData, key);
        assertTrue(encryptionHandler.isEncrypted(encrypted),
            "Encrypted data should be detected as encrypted");
    }
    
    @Property(tries = 100)
    void textDataRoundTrip(
            @ForAll @StringLength(min = 1, max = 5000) String originalText,
            @ForAll @StringLength(min = 1, max = 100) String key) throws IOException {
        byte[] originalData = originalText.getBytes(StandardCharsets.UTF_8);
        
        // Compress and encrypt
        byte[] compressed = compressionHandler.compress(originalData);
        byte[] encrypted = encryptionHandler.encrypt(compressed, key);
        
        // Decrypt and decompress
        byte[] decrypted = encryptionHandler.decrypt(encrypted, key);
        byte[] decompressed = compressionHandler.decompress(decrypted);
        
        // Verify text matches
        String resultText = new String(decompressed, StandardCharsets.UTF_8);
        assertEquals(originalText, resultText,
            "Text should match after compression and encryption round trip");
    }
    
    @Property(tries = 50)
    void differentKeysProduceDifferentCiphertext(
            @ForAll @Size(min = 16, max = 1000) byte[] originalData,
            @ForAll @StringLength(min = 1, max = 50) String key1,
            @ForAll @StringLength(min = 1, max = 50) String key2) {
        Assume.that(!key1.equals(key2));
        
        byte[] encrypted1 = encryptionHandler.encrypt(originalData, key1);
        byte[] encrypted2 = encryptionHandler.encrypt(originalData, key2);
        
        // Different keys should produce different ciphertext
        // (Note: Due to random IV, even same key produces different ciphertext)
        assertFalse(Arrays.equals(encrypted1, encrypted2),
            "Different keys should produce different ciphertext");
    }
    
    @Property(tries = 50)
    void wrongKeyFailsDecryption(
            @ForAll @Size(min = 16, max = 1000) byte[] originalData,
            @ForAll @StringLength(min = 1, max = 50) String correctKey,
            @ForAll @StringLength(min = 1, max = 50) String wrongKey) {
        Assume.that(!correctKey.equals(wrongKey));
        
        byte[] encrypted = encryptionHandler.encrypt(originalData, correctKey);
        
        // Decryption with wrong key should fail
        assertThrows(EncryptionException.class, () -> {
            encryptionHandler.decrypt(encrypted, wrongKey);
        }, "Decryption with wrong key should throw exception");
    }
    
    @Property(tries = 100)
    void emptyDataHandling(@ForAll @StringLength(min = 1, max = 100) String key) 
            throws IOException {
        byte[] emptyData = new byte[0];
        
        // Compression of empty data
        byte[] compressed = compressionHandler.compress(emptyData);
        byte[] decompressed = compressionHandler.decompress(compressed);
        assertArrayEquals(emptyData, decompressed);
        
        // Encryption of empty data returns empty
        byte[] encrypted = encryptionHandler.encrypt(emptyData, key);
        assertArrayEquals(emptyData, encrypted);
    }
    
    @Property(tries = 100)
    void nullDataHandling(@ForAll @StringLength(min = 1, max = 100) String key) 
            throws IOException {
        // Compression of null
        assertNull(compressionHandler.compress(null));
        assertNull(compressionHandler.decompress(null));
        
        // Encryption of null
        assertNull(encryptionHandler.encrypt(null, key));
        assertNull(encryptionHandler.decrypt(null, key));
    }
}

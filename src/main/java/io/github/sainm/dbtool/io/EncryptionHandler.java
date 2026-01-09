package io.github.sainm.dbtool.io;

import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

/**
 * Handler for AES encryption and decryption of data.
 * Uses AES-GCM mode for authenticated encryption.
 */
public class EncryptionHandler {
    
    private static final String ALGORITHM = "AES";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_IV_LENGTH = 12;
    private static final int GCM_TAG_LENGTH = 128;
    private static final int KEY_LENGTH = 256;
    private static final int BUFFER_SIZE = 8192;
    
    // Magic bytes to identify encrypted data
    private static final byte[] MAGIC_BYTES = {(byte) 0xDB, (byte) 0xE1};
    
    private final SecureRandom secureRandom;
    
    public EncryptionHandler() {
        this.secureRandom = new SecureRandom();
    }
    
    /**
     * Encrypts data using AES-GCM.
     *
     * @param data the data to encrypt
     * @param key  the encryption key (will be hashed to 256 bits)
     * @return encrypted data with IV prepended
     * @throws EncryptionException if encryption fails
     */
    public byte[] encrypt(byte[] data, String key) throws EncryptionException {
        if (data == null || data.length == 0) {
            return data;
        }
        
        try {
            SecretKey secretKey = deriveKey(key);
            byte[] iv = generateIv();
            
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            GCMParameterSpec parameterSpec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, parameterSpec);
            
            byte[] encryptedData = cipher.doFinal(data);
            
            // Format: MAGIC_BYTES + IV + encrypted data
            ByteBuffer buffer = ByteBuffer.allocate(
                MAGIC_BYTES.length + GCM_IV_LENGTH + encryptedData.length);
            buffer.put(MAGIC_BYTES);
            buffer.put(iv);
            buffer.put(encryptedData);
            
            return buffer.array();
        } catch (NoSuchAlgorithmException | NoSuchPaddingException | 
                 InvalidKeyException | InvalidAlgorithmParameterException |
                 IllegalBlockSizeException | BadPaddingException e) {
            throw new EncryptionException("Encryption failed", e);
        }
    }
    
    /**
     * Decrypts AES-GCM encrypted data.
     *
     * @param encryptedData the encrypted data with IV prepended
     * @param key           the decryption key
     * @return decrypted data
     * @throws EncryptionException if decryption fails
     */
    public byte[] decrypt(byte[] encryptedData, String key) throws EncryptionException {
        if (encryptedData == null || encryptedData.length == 0) {
            return encryptedData;
        }
        
        if (encryptedData.length < MAGIC_BYTES.length + GCM_IV_LENGTH + 1) {
            throw new EncryptionException("Invalid encrypted data: too short");
        }
        
        try {
            ByteBuffer buffer = ByteBuffer.wrap(encryptedData);
            
            // Verify magic bytes
            byte[] magic = new byte[MAGIC_BYTES.length];
            buffer.get(magic);
            if (!Arrays.equals(magic, MAGIC_BYTES)) {
                throw new EncryptionException("Invalid encrypted data: missing magic bytes");
            }
            
            // Extract IV
            byte[] iv = new byte[GCM_IV_LENGTH];
            buffer.get(iv);
            
            // Extract encrypted content
            byte[] cipherText = new byte[buffer.remaining()];
            buffer.get(cipherText);
            
            SecretKey secretKey = deriveKey(key);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            GCMParameterSpec parameterSpec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
            cipher.init(Cipher.DECRYPT_MODE, secretKey, parameterSpec);
            
            return cipher.doFinal(cipherText);
        } catch (NoSuchAlgorithmException | NoSuchPaddingException | 
                 InvalidKeyException | InvalidAlgorithmParameterException |
                 IllegalBlockSizeException | BadPaddingException e) {
            throw new EncryptionException("Decryption failed", e);
        }
    }

    
    /**
     * Encrypts data from input stream to output stream.
     *
     * @param input  the input stream
     * @param output the output stream
     * @param key    the encryption key
     * @throws EncryptionException if encryption fails
     * @throws IOException         if I/O fails
     */
    public void encrypt(InputStream input, OutputStream output, String key) 
            throws EncryptionException, IOException {
        try {
            SecretKey secretKey = deriveKey(key);
            byte[] iv = generateIv();
            
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            GCMParameterSpec parameterSpec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, parameterSpec);
            
            // Write magic bytes and IV
            output.write(MAGIC_BYTES);
            output.write(iv);
            
            // Encrypt and write data
            try (CipherOutputStream cos = new CipherOutputStream(output, cipher)) {
                byte[] buffer = new byte[BUFFER_SIZE];
                int len;
                while ((len = input.read(buffer)) != -1) {
                    cos.write(buffer, 0, len);
                }
            }
        } catch (NoSuchAlgorithmException | NoSuchPaddingException | 
                 InvalidKeyException | InvalidAlgorithmParameterException e) {
            throw new EncryptionException("Encryption failed", e);
        }
    }
    
    /**
     * Decrypts data from input stream to output stream.
     *
     * @param input  the encrypted input stream
     * @param output the output stream
     * @param key    the decryption key
     * @throws EncryptionException if decryption fails
     * @throws IOException         if I/O fails
     */
    public void decrypt(InputStream input, OutputStream output, String key) 
            throws EncryptionException, IOException {
        try {
            // Read and verify magic bytes
            byte[] magic = new byte[MAGIC_BYTES.length];
            if (input.read(magic) != MAGIC_BYTES.length || !Arrays.equals(magic, MAGIC_BYTES)) {
                throw new EncryptionException("Invalid encrypted data: missing magic bytes");
            }
            
            // Read IV
            byte[] iv = new byte[GCM_IV_LENGTH];
            if (input.read(iv) != GCM_IV_LENGTH) {
                throw new EncryptionException("Invalid encrypted data: incomplete IV");
            }
            
            SecretKey secretKey = deriveKey(key);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            GCMParameterSpec parameterSpec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
            cipher.init(Cipher.DECRYPT_MODE, secretKey, parameterSpec);
            
            // Decrypt and write data
            try (CipherInputStream cis = new CipherInputStream(input, cipher)) {
                byte[] buffer = new byte[BUFFER_SIZE];
                int len;
                while ((len = cis.read(buffer)) != -1) {
                    output.write(buffer, 0, len);
                }
            }
        } catch (NoSuchAlgorithmException | NoSuchPaddingException | 
                 InvalidKeyException | InvalidAlgorithmParameterException e) {
            throw new EncryptionException("Decryption failed", e);
        }
    }
    
    /**
     * Checks if data appears to be encrypted by this handler.
     *
     * @param data the data to check
     * @return true if data has encryption magic bytes
     */
    public boolean isEncrypted(byte[] data) {
        if (data == null || data.length < MAGIC_BYTES.length) {
            return false;
        }
        return data[0] == MAGIC_BYTES[0] && data[1] == MAGIC_BYTES[1];
    }
    
    /**
     * Checks if input stream appears to be encrypted.
     * Note: This method reads the first 2 bytes and resets the stream.
     *
     * @param input the input stream (must support mark/reset)
     * @return true if stream has encryption magic bytes
     * @throws IOException if reading fails
     */
    public boolean isEncrypted(InputStream input) throws IOException {
        if (!input.markSupported()) {
            throw new IOException("Input stream must support mark/reset");
        }
        
        input.mark(MAGIC_BYTES.length);
        byte[] magic = new byte[MAGIC_BYTES.length];
        int read = input.read(magic);
        input.reset();
        
        return read == MAGIC_BYTES.length && 
               magic[0] == MAGIC_BYTES[0] && magic[1] == MAGIC_BYTES[1];
    }
    
    /**
     * Generates a key from a password string.
     *
     * @param password the password
     * @return a 256-bit AES key
     */
    private SecretKey deriveKey(String password) throws NoSuchAlgorithmException {
        // Use SHA-256 to derive a 256-bit key from the password
        java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
        byte[] keyBytes = digest.digest(password.getBytes(StandardCharsets.UTF_8));
        return new SecretKeySpec(keyBytes, ALGORITHM);
    }
    
    /**
     * Generates a random IV for GCM mode.
     *
     * @return a 12-byte IV
     */
    private byte[] generateIv() {
        byte[] iv = new byte[GCM_IV_LENGTH];
        secureRandom.nextBytes(iv);
        return iv;
    }
    
    /**
     * Encodes encrypted data to Base64 string.
     *
     * @param encryptedData the encrypted data
     * @return Base64 encoded string
     */
    public String encodeToBase64(byte[] encryptedData) {
        return Base64.getEncoder().encodeToString(encryptedData);
    }
    
    /**
     * Decodes Base64 string to encrypted data.
     *
     * @param base64 the Base64 encoded string
     * @return encrypted data bytes
     */
    public byte[] decodeFromBase64(String base64) {
        return Base64.getDecoder().decode(base64);
    }
}

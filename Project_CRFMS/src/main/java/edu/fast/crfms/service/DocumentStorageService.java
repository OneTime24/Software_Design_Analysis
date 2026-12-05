package edu.fast.crfms.service;

import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.multipart.MultipartFile;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;

@Service
public class DocumentStorageService {
    private static final int NONCE_LENGTH = 12;
    private final SecretKeySpec key;
    private final Path directory;

    public DocumentStorageService(
            @Value("${driveeasy.document-directory:data/private-documents}") String directory) throws Exception {
        String secret = System.getenv().getOrDefault("DOCUMENT_ENCRYPTION_KEY",
                "local-demo-key-change-before-deployment");
        byte[] keyBytes = MessageDigest.getInstance("SHA-256").digest(secret.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        this.key = new SecretKeySpec(keyBytes, "AES");
        this.directory = Path.of(directory);
    }

    public String store(MultipartFile upload) {
        if (upload == null || upload.isEmpty()) throw new IllegalArgumentException("Select a document image first");
        if (upload.getSize() > 8 * 1024 * 1024) throw new IllegalArgumentException("Each document must be smaller than 8 MB");
        String contentType = upload.getContentType();
        if (contentType == null || !Set.of("image/jpeg", "image/png", "image/webp").contains(contentType.toLowerCase())) {
            throw new IllegalArgumentException("Upload a JPG, PNG, or WebP document image");
        }
        try {
            byte[] nonce = new byte[NONCE_LENGTH];
            new SecureRandom().nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, nonce));
            byte[] encrypted = cipher.doFinal(upload.getBytes());
            byte[] stored = new byte[nonce.length + encrypted.length];
            System.arraycopy(nonce, 0, stored, 0, nonce.length);
            System.arraycopy(encrypted, 0, stored, nonce.length, encrypted.length);
            Files.createDirectories(directory);
            String reference = UUID.randomUUID().toString();
            Files.write(directory.resolve(reference + ".enc"), stored);
            return reference + ".enc|" + contentType;
        } catch (Exception ex) {
            throw new IllegalStateException("Could not securely store the uploaded document", ex);
        }
    }

    public DocumentContent read(String storedReference) {
        String[] parts = storedReference.split("\\|", 2);
        if (parts.length != 2 || !parts[0].matches("[0-9a-f-]{36}\\.enc")) {
            throw new IllegalArgumentException("Invalid document reference");
        }
        try {
            byte[] stored = Files.readAllBytes(directory.resolve(parts[0]));
            if (stored.length <= NONCE_LENGTH) throw new IllegalStateException("Encrypted document is incomplete");
            byte[] nonce = Arrays.copyOfRange(stored, 0, NONCE_LENGTH);
            byte[] encrypted = Arrays.copyOfRange(stored, NONCE_LENGTH, stored.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, nonce));
            return new DocumentContent(cipher.doFinal(encrypted), parts[1]);
        } catch (Exception ex) {
            throw new IllegalStateException("Could not securely read the uploaded document", ex);
        }
    }

    public record DocumentContent(byte[] bytes, String contentType) {}
}

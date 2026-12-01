package com.linhtn.authory_service.modules.auth.infrastructure.security;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.linhtn.authory_service.config.security.config.SecurityProperties;

/**
 * AES-256-GCM encryptor for TOTP secrets stored in {@code auth.user_mfa.secret}.
 *
 * <p>Encrypted values are prefixed with {@code enc:v1:}. Any legacy plaintext rows without this
 * prefix remain transparently readable during gradual migration.
 */
@Component
public class MfaSecretEncryptor {

    private static final String PREFIX = "enc:v1:";
    private static final String CIPHER_ALGORITHM = "AES/GCM/NoPadding";
    private static final int GCM_IV_LENGTH = 12;
    private static final int GCM_TAG_BITS = 128;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final SecretKey secretKey;

    @Autowired
    public MfaSecretEncryptor(SecurityProperties securityProperties) {
        this(resolveRawKey(securityProperties));
    }

    public MfaSecretEncryptor(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            throw new IllegalStateException(
                    "authory-server-impl.mfa.encryption-key must be configured");
        }
        this.secretKey = new SecretKeySpec(deriveAes256Key(rawKey), "AES");
    }

    public String encrypt(String plaintext) {
        if (plaintext == null || plaintext.isBlank() || plaintext.startsWith(PREFIX)) {
            return plaintext;
        }
        try {
            byte[] iv = new byte[GCM_IV_LENGTH];
            SECURE_RANDOM.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(CIPHER_ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] cipherText = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

            ByteBuffer buffer = ByteBuffer.allocate(iv.length + cipherText.length);
            buffer.put(iv);
            buffer.put(cipherText);
            return PREFIX + Base64.getEncoder().encodeToString(buffer.array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Failed to encrypt MFA secret", e);
        }
    }

    public String decrypt(String storedValue) {
        if (storedValue == null || storedValue.isBlank()) {
            return storedValue;
        }
        if (!storedValue.startsWith(PREFIX)) {
            // Backward compatibility for legacy unencrypted secrets
            return storedValue;
        }
        try {
            byte[] combined = Base64.getDecoder().decode(storedValue.substring(PREFIX.length()));
            if (combined.length <= GCM_IV_LENGTH) {
                throw new IllegalStateException("Corrupted encrypted MFA secret payload");
            }
            byte[] iv = new byte[GCM_IV_LENGTH];
            byte[] cipherText = new byte[combined.length - GCM_IV_LENGTH];
            System.arraycopy(combined, 0, iv, 0, GCM_IV_LENGTH);
            System.arraycopy(combined, GCM_IV_LENGTH, cipherText, 0, cipherText.length);

            Cipher cipher = Cipher.getInstance(CIPHER_ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] plainBytes = cipher.doFinal(cipherText);
            return new String(plainBytes, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Failed to decrypt MFA secret", e);
        }
    }

    private static String resolveRawKey(SecurityProperties properties) {
        if (properties != null
                && properties.getMfa() != null
                && properties.getMfa().getEncryptionKey() != null
                && !properties.getMfa().getEncryptionKey().isBlank()) {
            return properties.getMfa().getEncryptionKey();
        }
        if (properties != null
                && properties.getJwt() != null
                && properties.getJwt().getSecretKey() != null
                && !properties.getJwt().getSecretKey().isBlank()) {
            return properties.getJwt().getSecretKey();
        }
        return null;
    }

    private static byte[] deriveAes256Key(String rawKey) {
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            return sha256.digest(rawKey.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}

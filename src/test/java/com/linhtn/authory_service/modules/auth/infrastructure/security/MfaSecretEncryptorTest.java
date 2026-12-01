package com.linhtn.authory_service.modules.auth.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MfaSecretEncryptorTest {

    @Test
    @DisplayName("Should encrypt with AES-256-GCM using random IV and decrypt back to original")
    void shouldEncryptAndDecryptRoundTrip() {
        MfaSecretEncryptor encryptor = new MfaSecretEncryptor("unit-test-aes-256-encryption-key");
        String base32 = "JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP";

        String enc1 = encryptor.encrypt(base32);
        String enc2 = encryptor.encrypt(base32);

        assertThat(enc1).startsWith("enc:v1:");
        assertThat(enc2).startsWith("enc:v1:");
        assertThat(enc1).isNotEqualTo(enc2);
        assertThat(encryptor.decrypt(enc1)).isEqualTo(base32);
        assertThat(encryptor.decrypt(enc2)).isEqualTo(base32);
    }

    @Test
    @DisplayName("Should transparently read legacy unencrypted plaintext secrets")
    void shouldReadLegacyPlaintextSecret() {
        MfaSecretEncryptor encryptor = new MfaSecretEncryptor("unit-test-aes-256-encryption-key");
        String legacy = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";

        assertThat(encryptor.decrypt(legacy)).isEqualTo(legacy);
    }
}

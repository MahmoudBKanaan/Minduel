package com.minduel.identity.infrastructure.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class AesGcmIdentityCryptoTest {
    private final AesGcmIdentityCrypto crypto = new AesGcmIdentityCrypto(
            "identity-hmac-key-material-32bytes".getBytes(StandardCharsets.UTF_8),
            "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));

    @Test
    void hashesDeterministicallyButEncryptsWithRandomizedAesGcm() {
        assertThat(crypto.emailLookupHash("person@example.invalid"))
                .containsExactly(crypto.emailLookupHash("person@example.invalid"));
        assertThat(crypto.hashToken("opaque-token")).containsExactly(crypto.hashToken("opaque-token"));
        assertThat(crypto.encryptEmail("person@example.invalid"))
                .isNotEqualTo(crypto.encryptEmail("person@example.invalid"));
    }

    @Test
    void privateExportRoundTripsUnicodeAndRejectsTampering() {
        byte[] encrypted = crypto.encryptEmail("اسم المستخدم");
        assertThat(crypto.decryptEmail(encrypted)).isEqualTo("اسم المستخدم");
        encrypted[encrypted.length - 1] ^= 1;
        assertThatThrownBy(() -> crypto.decryptEmail(encrypted)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> crypto.decryptEmail(new byte[4])).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void emitsFullEntropyOpaqueTokensAndRejectsShortKeys() {
        assertThat(crypto.generateOpaqueToken()).hasSize(43);
        assertThatThrownBy(() -> new AesGcmIdentityCrypto(new byte[31], new byte[32]))
                .isInstanceOf(IllegalArgumentException.class);
    }
}

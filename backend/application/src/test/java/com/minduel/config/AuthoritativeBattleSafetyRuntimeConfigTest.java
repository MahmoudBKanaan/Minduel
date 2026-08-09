package com.minduel.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

final class AuthoritativeBattleSafetyRuntimeConfigTest {

    @Test
    void reportNotesUseAuthenticatedRandomisedEncryption() {
        byte[] key = new byte[32];
        Arrays.fill(key, (byte) 0x5a);
        AuthoritativeBattleSafetyRuntimeConfig.AesGcmSensitiveNoteCipher cipher =
                new AuthoritativeBattleSafetyRuntimeConfig.AesGcmSensitiveNoteCipher(key);

        byte[] first = cipher.encrypt("sensitive moderation note");
        byte[] second = cipher.encrypt("sensitive moderation note");

        assertThat(first).isNotEqualTo(second);
        assertThat(new String(first, StandardCharsets.UTF_8)).doesNotContain("sensitive moderation note");
        assertThat(first[0]).isEqualTo((byte) 1);
    }

    @Test
    void blankReportNotesAreNotPersistedAsCiphertext() {
        AuthoritativeBattleSafetyRuntimeConfig.AesGcmSensitiveNoteCipher cipher =
                new AuthoritativeBattleSafetyRuntimeConfig.AesGcmSensitiveNoteCipher(new byte[32]);

        assertThat(cipher.encrypt(null)).isNull();
        assertThat(cipher.encrypt("   ")).isNull();
    }
}

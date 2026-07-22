package com.minduel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.common.security.EncryptionService;
import com.minduel.common.security.EncryptionService.EncryptionException;
import com.minduel.common.security.EncryptionService.ParsedEnvelope;
import com.minduel.common.security.InMemoryDataKeyProvider;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EncryptionServiceTest {

    private InMemoryDataKeyProvider kms;
    private EncryptionService encryption;
    private final Map<String, String> context =
            Map.of("field", "report_note", "accountId", "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");

    @BeforeEach
    void setUp() {
        byte[] master = new byte[32];
        for (int i = 0; i < master.length; i++) {
            master[i] = (byte) (i + 3);
        }
        kms = new InMemoryDataKeyProvider("kms-v1", master);
        encryption = new EncryptionService(kms);
    }

    @Test
    void roundTripPreservesPlaintext() {
        byte[] plain = "restricted diagnostic".getBytes(StandardCharsets.UTF_8);
        String envelope = encryption.encrypt(plain, context);
        assertTrue(envelope.startsWith("v1$aes-256-gcm$kms-v1$"));
        assertArrayEquals(plain, encryption.decrypt(envelope, context));
        assertEquals("hello", encryption.decryptUtf8(encryption.encryptUtf8("hello", context), context));
    }

    @Test
    void contextMismatchIsRejected() {
        String envelope = encryption.encryptUtf8("secret-payload", context);
        Map<String, String> wrong = Map.of("field", "report_note", "accountId", "other-account");
        assertThrows(EncryptionException.class, () -> encryption.decrypt(envelope, wrong));
        assertThrows(
                EncryptionException.class,
                () -> encryption.decrypt(
                        envelope, Map.of("field", "other_field", "accountId", context.get("accountId"))));
    }

    @Test
    void tamperRejectionOnCiphertextAndEnvelope() {
        String envelope = encryption.encryptUtf8("tamper-me", context);
        ParsedEnvelope parsed = encryption.parseEnvelope(envelope);
        // Flip a bit in the packed ciphertext segment.
        String[] segments = envelope.split("\\$", -1);
        char[] ciphertext = segments[4].toCharArray();
        ciphertext[0] = ciphertext[0] == 'A' ? 'B' : 'A';
        segments[4] = new String(ciphertext);
        String tampered = String.join("$", segments);
        assertThrows(EncryptionException.class, () -> encryption.decrypt(tampered, context));

        String broken = envelope.substring(0, envelope.length() / 2);
        assertThrows(EncryptionException.class, () -> encryption.decrypt(broken, context));
        assertEquals("kms-v1", parsed.keyVersion());
    }

    @Test
    void rotationReencryptsUnderNewKeyVersion() {
        String original = encryption.encryptUtf8("rotate-me", context);
        assertFalse(encryption.needsRotation(original));

        byte[] master2 = new byte[32];
        for (int i = 0; i < master2.length; i++) {
            master2[i] = (byte) (50 - i);
        }
        kms.rotate("kms-v2", master2);
        assertTrue(encryption.needsRotation(original));

        String rotated = encryption.reencrypt(original, context);
        assertNotEquals(original, rotated);
        assertTrue(rotated.contains("$kms-v2$"));
        assertFalse(encryption.needsRotation(rotated));
        assertEquals("rotate-me", encryption.decryptUtf8(rotated, context));
        // Old envelope still decrypts while master v1 retained.
        assertEquals("rotate-me", encryption.decryptUtf8(original, context));
    }

    @Test
    void emptyContextRejected() {
        assertThrows(IllegalArgumentException.class, () -> encryption.encryptUtf8("x", Map.of()));
    }
}

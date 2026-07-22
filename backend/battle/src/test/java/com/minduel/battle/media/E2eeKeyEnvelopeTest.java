package com.minduel.battle.media;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.media.E2eeKeyEnvelopeService;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Ticket 1367: E2EE envelopes — two recipients, tamper rejection, no persistence/logging of
 * plaintext keys (KB D-035 / §24.4).
 */
@DisplayName("1367 E2eeKeyEnvelope")
final class E2eeKeyEnvelopeTest {

    @Test
    void twoRecipientsReceiveDistinctEnvelopesForSameBattleKey() {
        E2eeKeyEnvelopeService service = new E2eeKeyEnvelopeService();
        UUID battleId = UUID.randomUUID();
        UUID accountA = UUID.randomUUID();
        UUID accountB = UUID.randomUUID();
        String pubA = "pub-a-" + "A".repeat(40);
        String pubB = "pub-b-" + "B".repeat(40);

        String envelopeA = service.wrapForParticipant(battleId, accountA, pubA);
        String envelopeB = service.wrapForParticipant(battleId, accountB, pubB);

        assertNotEquals(envelopeA, envelopeB);
        assertTrue(envelopeA.startsWith("v1."));
        assertTrue(envelopeB.startsWith("v1."));

        byte[] keyA = service.unwrapForParticipant(battleId, accountA, pubA, envelopeA);
        byte[] keyB = service.unwrapForParticipant(battleId, accountB, pubB, envelopeB);
        // Same underlying battle media key for both seats
        assertArrayEquals(keyA, keyB);
        Arrays.fill(keyA, (byte) 0);
        Arrays.fill(keyB, (byte) 0);
    }

    @Test
    void rejectsTamperedEnvelopeAndWrongRecipient() {
        E2eeKeyEnvelopeService service = new E2eeKeyEnvelopeService();
        UUID battleId = UUID.randomUUID();
        UUID accountA = UUID.randomUUID();
        UUID accountB = UUID.randomUUID();
        String pubA = "tamper-a-" + "A".repeat(36);
        String pubB = "tamper-b-" + "B".repeat(36);

        String envelopeA = service.wrapForParticipant(battleId, accountA, pubA);

        // Wrong recipient public key / account
        assertThrows(
                SecurityException.class,
                () -> service.unwrapForParticipant(battleId, accountA, pubB, envelopeA));
        assertThrows(
                SecurityException.class,
                () -> service.unwrapForParticipant(battleId, accountB, pubA, envelopeA));

        // Bit-flip tamper in ciphertext
        String tampered = flipLastPayloadByte(envelopeA);
        assertThrows(
                SecurityException.class,
                () -> service.unwrapForParticipant(battleId, accountA, pubA, tampered));

        // Truncated / garbage
        assertThrows(
                SecurityException.class,
                () -> service.unwrapForParticipant(battleId, accountA, pubA, "v1.not-valid"));
        assertThrows(
                IllegalArgumentException.class,
                () -> service.unwrapForParticipant(battleId, accountA, pubA, "v0.abc"));
    }

    @Test
    void doesNotPersistPlaintextAndDoesNotLogKeyMaterial() throws Exception {
        E2eeKeyEnvelopeService service = new E2eeKeyEnvelopeService();
        UUID battleId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        String pub = "nolog-" + "N".repeat(40);

        CapturingHandler handler = new CapturingHandler();
        Logger logger = Logger.getLogger(E2eeKeyEnvelopeService.class.getName());
        logger.addHandler(handler);
        try {
            String envelope = service.wrapForParticipant(battleId, accountId, pub);
            byte[] mediaKey = service.unwrapForParticipant(battleId, accountId, pub, envelope);
            String keyB64 = Base64.getEncoder().encodeToString(mediaKey);

            assertFalse(service.persistsPlaintextToDisk());
            assertTrue(service.hasInMemoryKey(battleId));

            // No filesystem dump of the key map under java.io.tmpdir
            Path tmp = Path.of(System.getProperty("java.io.tmpdir"));
            try (var walk = Files.walk(tmp, 1)) {
                assertFalse(
                        walk.filter(Files::isRegularFile)
                                .anyMatch(p -> p.getFileName().toString().contains(battleId.toString())),
                        "battle id must not appear as a key dump file in tmp");
            }

            // JUL logger for this class must not contain the raw key
            for (String message : handler.messages()) {
                assertFalse(message.contains(keyB64));
                assertFalse(message.contains(new String(mediaKey, StandardCharsets.ISO_8859_1)));
            }

            // Reflective field holds only in-memory map, not a Path
            Field field = E2eeKeyEnvelopeService.class.getDeclaredField("mediaKeysByBattle");
            field.setAccessible(true);
            Object map = field.get(service);
            assertTrue(map instanceof java.util.Map);
            assertFalse(map instanceof java.nio.file.Path);

            service.destroyBattleKey(battleId);
            assertFalse(service.hasInMemoryKey(battleId));
            Arrays.fill(mediaKey, (byte) 0);
        } finally {
            logger.removeHandler(handler);
        }
    }

    private static String flipLastPayloadByte(String envelope) {
        byte[] packed = Base64.getUrlDecoder().decode(envelope.substring(3));
        packed[packed.length - 1] ^= 0x01;
        return "v1." + Base64.getUrlEncoder().withoutPadding().encodeToString(packed);
    }

    private static final class CapturingHandler extends Handler {
        private final java.util.List<String> messages = new java.util.ArrayList<>();

        @Override
        public void publish(LogRecord record) {
            if (record.getMessage() != null) {
                messages.add(record.getMessage());
            }
        }

        @Override
        public void flush() {}

        @Override
        public void close() {}

        java.util.List<String> messages() {
            return messages;
        }
    }
}

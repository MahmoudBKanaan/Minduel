package com.minduel.battle.media;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.media.E2eeKeyEnvelopeService;
import com.minduel.battle.testutil.TestE2eeClient;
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

/** Persistence, tamper, and logging controls for the P-256 E2EE envelope. */
@DisplayName("E2EE envelope operational controls")
final class E2eeKeyEnvelopeTest {
    @Test
    void rejectsCiphertextTampering() {
        E2eeKeyEnvelopeService service = new E2eeKeyEnvelopeService();
        UUID battleId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        try (TestE2eeClient client = TestE2eeClient.create()) {
            String envelope = service.wrapForParticipant(battleId, accountId, client.publicKey());
            String[] parts = envelope.split("\\.");
            byte[] ciphertext = Base64.getUrlDecoder().decode(parts[4]);
            ciphertext[ciphertext.length - 1] ^= 1;
            parts[4] = Base64.getUrlEncoder().withoutPadding().encodeToString(ciphertext);
            String tampered = String.join(".", parts);
            assertThrows(SecurityException.class, () -> client.unwrap(battleId, accountId, tampered));
        }
    }

    @Test
    void doesNotPersistOrLogPlaintextKeyMaterial() throws Exception {
        E2eeKeyEnvelopeService service = new E2eeKeyEnvelopeService();
        UUID battleId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        CapturingHandler handler = new CapturingHandler();
        Logger logger = Logger.getLogger(E2eeKeyEnvelopeService.class.getName());
        logger.addHandler(handler);
        try (TestE2eeClient client = TestE2eeClient.create()) {
            byte[] mediaKey = client.unwrap(
                    battleId, accountId, service.wrapForParticipant(battleId, accountId, client.publicKey()));
            String keyB64 = Base64.getEncoder().encodeToString(mediaKey);
            assertFalse(service.persistsPlaintextToDisk());
            assertTrue(service.hasInMemoryKey(battleId));

            Path tmp = Path.of(System.getProperty("java.io.tmpdir"));
            try (var walk = Files.walk(tmp, 1)) {
                assertFalse(walk.filter(Files::isRegularFile)
                        .anyMatch(path -> path.getFileName().toString().contains(battleId.toString())));
            }
            for (String message : handler.messages()) {
                assertFalse(message.contains(keyB64));
                assertFalse(message.contains(new String(mediaKey, StandardCharsets.ISO_8859_1)));
            }

            Field field = E2eeKeyEnvelopeService.class.getDeclaredField("mediaKeysByBattle");
            field.setAccessible(true);
            assertTrue(field.get(service) instanceof java.util.Map);
            service.destroyBattleKey(battleId);
            assertFalse(service.hasInMemoryKey(battleId));
            Arrays.fill(mediaKey, (byte) 0);
        } finally {
            logger.removeHandler(handler);
        }
    }

    private static final class CapturingHandler extends Handler {
        private final java.util.List<String> messages = new java.util.ArrayList<>();

        @Override
        public void publish(LogRecord record) {
            if (record.getMessage() != null) messages.add(record.getMessage());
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

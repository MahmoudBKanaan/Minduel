package com.minduel.battle.application.media;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("1359 E2eeKeyEnvelopeService")
final class E2eeKeyEnvelopeServiceTest {
    private final E2eeKeyEnvelopeService service = new E2eeKeyEnvelopeService();

    @Test
    void wrapsSeparatelyPerParticipantAndNeverReturnsPlaintextKeyBytes() {
        UUID battleId = UUID.randomUUID();
        UUID accountA = UUID.randomUUID();
        UUID accountB = UUID.randomUUID();
        String pubA = "A".repeat(64);
        String pubB = "B".repeat(64);

        String envelopeA = service.wrapForParticipant(battleId, accountA, pubA);
        String envelopeB = service.wrapForParticipant(battleId, accountB, pubB);

        assertTrue(envelopeA.startsWith("v1."));
        assertTrue(envelopeB.startsWith("v1."));
        assertNotEquals(envelopeA, envelopeB);
        assertTrue(service.hasInMemoryKey(battleId));
        // Envelopes are opaque — not equal to public keys or trivial encodings of key material
        assertFalse(envelopeA.contains(pubA));
        assertFalse(envelopeB.contains(pubB));
    }

    @Test
    void sameParticipantPublicKeyProducesDistinctEnvelopesAcrossBattles() {
        UUID accountId = UUID.randomUUID();
        String pub = "C".repeat(48);
        String e1 = service.wrapForParticipant(UUID.randomUUID(), accountId, pub);
        String e2 = service.wrapForParticipant(UUID.randomUUID(), accountId, pub);
        assertNotEquals(e1, e2);
    }

    @Test
    void destroyBattleKeyRemovesInMemoryPlaintext() {
        UUID battleId = UUID.randomUUID();
        service.wrapForParticipant(battleId, UUID.randomUUID(), "D".repeat(40));
        assertTrue(service.hasInMemoryKey(battleId));
        service.destroyBattleKey(battleId);
        assertFalse(service.hasInMemoryKey(battleId));
        service.destroyBattleKey(battleId); // idempotent
    }

    @Test
    void rejectsWeakPublicKeyMaterial() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.wrapForParticipant(UUID.randomUUID(), UUID.randomUUID(), "short"));
    }
}

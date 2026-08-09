package com.minduel.battle.application.media;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.testutil.TestE2eeClient;
import java.util.Arrays;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("E2eeKeyEnvelopeService P-256 envelope")
final class E2eeKeyEnvelopeServiceTest {
    private final E2eeKeyEnvelopeService service = new E2eeKeyEnvelopeService();

    @Test
    void twoAuthorisedClientsRecoverTheSameBattleKeyThroughRealKeyAgreement() {
        UUID battleId = UUID.randomUUID();
        UUID accountA = UUID.randomUUID();
        UUID accountB = UUID.randomUUID();
        try (TestE2eeClient clientA = TestE2eeClient.create();
                TestE2eeClient clientB = TestE2eeClient.create()) {
            String envelopeA = service.wrapForParticipant(battleId, accountA, clientA.publicKey());
            String envelopeB = service.wrapForParticipant(battleId, accountB, clientB.publicKey());
            byte[] keyA = clientA.unwrap(battleId, accountA, envelopeA);
            byte[] keyB = clientB.unwrap(battleId, accountB, envelopeB);
            try {
                assertTrue(envelopeA.startsWith("v2."));
                assertNotEquals(envelopeA, envelopeB);
                assertArrayEquals(keyA, keyB);
                assertTrue(service.hasInMemoryKey(battleId));
            } finally {
                Arrays.fill(keyA, (byte) 0);
                Arrays.fill(keyB, (byte) 0);
            }
        }
    }

    @Test
    void envelopeCannotBeTransplantedToAnotherClientAccountOrBattle() {
        UUID battleId = UUID.randomUUID();
        UUID accountA = UUID.randomUUID();
        UUID accountB = UUID.randomUUID();
        try (TestE2eeClient clientA = TestE2eeClient.create();
                TestE2eeClient clientB = TestE2eeClient.create()) {
            String envelope = service.wrapForParticipant(battleId, accountA, clientA.publicKey());
            assertThrows(SecurityException.class, () -> clientB.unwrap(battleId, accountA, envelope));
            assertThrows(SecurityException.class, () -> clientA.unwrap(battleId, accountB, envelope));
            assertThrows(SecurityException.class, () -> clientA.unwrap(UUID.randomUUID(), accountA, envelope));
        }
    }

    @Test
    void restartedClientCanRecoverSameLiveBattleKeyButOnlyWithNewEnvelope() {
        UUID battleId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        byte[] original;
        try (TestE2eeClient first = TestE2eeClient.create()) {
            original = first.unwrap(
                    battleId, accountId, service.wrapForParticipant(battleId, accountId, first.publicKey()));
        }
        try (TestE2eeClient restarted = TestE2eeClient.create()) {
            String recoveredEnvelope = service.wrapForParticipant(battleId, accountId, restarted.publicKey());
            byte[] recovered = restarted.unwrap(battleId, accountId, recoveredEnvelope);
            try {
                assertArrayEquals(original, recovered);
            } finally {
                Arrays.fill(recovered, (byte) 0);
            }
        } finally {
            Arrays.fill(original, (byte) 0);
        }
    }

    @Test
    void destroyBattleKeyRemovesInMemoryPlaintextAndNextEnvelopeUsesNewKey() {
        UUID battleId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        try (TestE2eeClient client = TestE2eeClient.create()) {
            byte[] first = client.unwrap(
                    battleId, accountId, service.wrapForParticipant(battleId, accountId, client.publicKey()));
            service.destroyBattleKey(battleId);
            assertFalse(service.hasInMemoryKey(battleId));
            byte[] second = client.unwrap(
                    battleId, accountId, service.wrapForParticipant(battleId, accountId, client.publicKey()));
            try {
                assertFalse(Arrays.equals(first, second));
            } finally {
                Arrays.fill(first, (byte) 0);
                Arrays.fill(second, (byte) 0);
            }
        }
    }

    @Test
    void rejectsStringsThatAreNotEncodedP256PublicKeys() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.wrapForParticipant(UUID.randomUUID(), UUID.randomUUID(), "A".repeat(128)));
        assertFalse(service.persistsPlaintextToDisk());
    }
}

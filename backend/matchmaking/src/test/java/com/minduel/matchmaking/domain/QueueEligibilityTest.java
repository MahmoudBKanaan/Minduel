package com.minduel.matchmaking.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.domain.QueueEligibility.DenialReason;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class QueueEligibilityTest {

    @Test
    void allowedHasNoDenialReason() {
        QueueEligibility eligibility = QueueEligibility.allowed();
        assertTrue(eligibility.allowed());
        assertFalse(eligibility.denied());
        assertTrue(eligibility.reason().isEmpty());
        assertEquals("ALLOWED", eligibility.publicReasonCode());
        assertTrue(eligibility.publicMessage().toLowerCase().contains("eligible"));
    }

    @Test
    void deniedExposesExplicitReasonWithoutPeerOrThresholdLeak() {
        for (DenialReason reason : DenialReason.values()) {
            QueueEligibility eligibility = QueueEligibility.denied(reason);
            assertTrue(eligibility.denied());
            assertEquals(reason, eligibility.reason().orElseThrow());
            assertEquals(reason.name(), eligibility.publicReasonCode());
            String message = eligibility.publicMessage();
            assertFalse(message.isBlank());
            QueueEligibility.assertSafePublicText(message);
            assertFalse(message.toLowerCase().contains("threshold"));
            assertFalse(message.toLowerCase().contains("blocked by"));
            assertFalse(message.toLowerCase().contains("user id"));
            assertFalse(message.contains(UUID.randomUUID().toString()));
        }
    }

    @Test
    void pairingUnavailableDoesNotRevealOtherUser() {
        QueueEligibility eligibility = QueueEligibility.denied(DenialReason.PAIRING_UNAVAILABLE);
        assertEquals("PAIRING_UNAVAILABLE", eligibility.publicReasonCode());
        assertFalse(eligibility.publicMessage().toLowerCase().contains("account"));
        assertFalse(eligibility.publicMessage().toLowerCase().contains("block"));
    }

    @Test
    void temporarilyRestrictedDoesNotRevealNumericThreshold() {
        QueueEligibility eligibility = QueueEligibility.denied(DenialReason.TEMPORARILY_RESTRICTED);
        assertFalse(eligibility.publicMessage().matches(".*\\b\\d+\\b.*seconds.*"));
        assertFalse(eligibility.publicMessage().toLowerCase().contains("rate limit of"));
    }

    @Test
    void assertSafePublicTextRejectsLeaks() {
        assertThrows(
                IllegalArgumentException.class,
                () -> QueueEligibility.assertSafePublicText("blocked by account " + UUID.randomUUID()));
        assertThrows(
                IllegalArgumentException.class,
                () -> QueueEligibility.assertSafePublicText("exceeded threshold 17"));
        QueueEligibility.assertSafePublicText("Matching is not available under current settings.");
    }

    @Test
    void deniedRequiresReason() {
        assertThrows(NullPointerException.class, () -> QueueEligibility.denied(null));
    }
}

package com.minduel.matchmaking.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.domain.QueueEligibility.DenialReason;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Ticket 2394: commercial random matching blocked without production-approved assessment/vector
 * version (KB assessment-policy release_rule, BR-004).
 */
final class CommercialRandomMatchingPolicyTest {

    @Test
    void blocksWhenNoProductionApprovedCatalogueEvenIfPersonalVectorComplete() {
        QueueEligibility outcome = CommercialRandomMatchingPolicy.evaluateRandomMatching(false, true);
        assertTrue(outcome.denied());
        assertEquals(
                DenialReason.ASSESSMENT_NOT_PRODUCTION_APPROVED,
                outcome.reason().orElseThrow());
        assertEquals("ASSESSMENT_NOT_PRODUCTION_APPROVED", outcome.publicReasonCode());
        assertTrue(outcome.publicMessage().toLowerCase().contains("production-approved"));
        QueueEligibility.assertSafePublicText(outcome.publicMessage());
    }

    @Test
    void requiresPersonalVectorAfterCatalogueApproved() {
        QueueEligibility outcome = CommercialRandomMatchingPolicy.evaluateRandomMatching(true, false);
        assertTrue(outcome.denied());
        assertEquals(DenialReason.ASSESSMENT_REQUIRED, outcome.reason().orElseThrow());
    }

    @Test
    void permitsOnlyWhenBothCatalogueAndPersonalVectorReady() {
        QueueEligibility outcome = CommercialRandomMatchingPolicy.evaluateRandomMatching(true, true);
        assertTrue(outcome.allowed());
        assertEquals("ALLOWED", outcome.publicReasonCode());
    }

    @ParameterizedTest
    @CsvSource({
        "false, false, ASSESSMENT_NOT_PRODUCTION_APPROVED",
        "false, true, ASSESSMENT_NOT_PRODUCTION_APPROVED",
        "true, false, ASSESSMENT_REQUIRED",
        "true, true, ALLOWED"
    })
    void matrix(boolean productionApproved, boolean personalVector, String expectedCode) {
        QueueEligibility outcome =
                CommercialRandomMatchingPolicy.evaluateRandomMatching(productionApproved, personalVector);
        assertEquals(expectedCode, outcome.publicReasonCode());
        if (!"ALLOWED".equals(expectedCode)) {
            assertFalse(outcome.allowed());
        }
    }
}

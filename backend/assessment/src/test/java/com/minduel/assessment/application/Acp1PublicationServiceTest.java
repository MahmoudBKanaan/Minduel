package com.minduel.assessment.application;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.assessment.application.Acp1PublicationService.Acp1PublicationRejectedException;
import com.minduel.assessment.domain.Acp1ApprovalState;
import com.minduel.assessment.domain.Acp1SignedManifest;
import com.minduel.assessment.domain.AssessmentVersion;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Ticket 2372: backend publication rejects ACP-1 when manifest is not PRODUCTION_APPROVED.
 */
final class Acp1PublicationServiceTest {
    private static final String HASH = "a".repeat(64);
    private static final String WEIGHT_HASH = "b".repeat(64);
    private static final Instant SIGNED = Instant.parse("2026-07-26T18:00:00Z");

    private final Acp1PublicationService service = new Acp1PublicationService();

    @Test
    void acceptsProductionApprovedManifestMatchingVersionHash() {
        UUID author = UUID.randomUUID();
        UUID reviewer = UUID.randomUUID();
        UUID prod = UUID.randomUUID();
        Acp1SignedManifest manifest = productionManifest(author, reviewer, prod, HASH);
        AssessmentVersion version = AssessmentVersion.draft(UUID.randomUUID(), "1.0.0", 100, "AV-1", HASH, SIGNED)
                .submitForReview()
                .approve(reviewer);
        assertDoesNotThrow(() -> service.assertPublicationAllowed(manifest, version));
        assertDoesNotThrow(() -> service.assertManifestProductionApproved(manifest));
    }

    @ParameterizedTest
    @EnumSource(
            value = Acp1ApprovalState.class,
            names = {"CANDIDATE", "PILOT", "CALIBRATED", "REJECTED", "DEPRECATED"})
    void rejectsNonProductionApprovedStates(Acp1ApprovalState state) {
        UUID author = UUID.randomUUID();
        UUID reviewer = UUID.randomUUID();
        Acp1SignedManifest manifest = new Acp1SignedManifest(
                "ACP-1",
                "0.1-candidate",
                state,
                HASH,
                WEIGHT_HASH,
                "cal-0",
                "deadbeef",
                author,
                reviewer,
                null,
                SIGNED,
                "SHA256-DETACHED",
                "c".repeat(64));
        Acp1PublicationRejectedException ex = assertThrows(
                Acp1PublicationRejectedException.class, () -> service.assertManifestProductionApproved(manifest));
        assertTrue(ex.getMessage().contains("PRODUCTION_APPROVED"));
        assertTrue(ex.getMessage().contains(state.name()));
    }

    @Test
    void rejectsContentHashMismatchEvenWhenProductionApproved() {
        UUID author = UUID.randomUUID();
        UUID reviewer = UUID.randomUUID();
        UUID prod = UUID.randomUUID();
        Acp1SignedManifest manifest = productionManifest(author, reviewer, prod, HASH);
        String otherHash = "d".repeat(64);
        AssessmentVersion version = AssessmentVersion.draft(UUID.randomUUID(), "1.0.0", 100, "AV-1", otherHash, SIGNED)
                .submitForReview()
                .approve(reviewer);
        Acp1PublicationRejectedException ex = assertThrows(
                Acp1PublicationRejectedException.class, () -> service.assertPublicationAllowed(manifest, version));
        assertTrue(ex.getMessage().toLowerCase().contains("hash"));
    }

    @Test
    void productionApprovedEnumAllowsPublication() {
        assertEquals(true, Acp1ApprovalState.PRODUCTION_APPROVED.allowsProductionPublication());
        assertEquals(false, Acp1ApprovalState.CANDIDATE.allowsProductionPublication());
        assertEquals(false, Acp1ApprovalState.PILOT.allowsProductionPublication());
        assertEquals(false, Acp1ApprovalState.CALIBRATED.allowsProductionPublication());
    }

    private static Acp1SignedManifest productionManifest(UUID author, UUID reviewer, UUID prod, String contentHash) {
        return new Acp1SignedManifest(
                "ACP-1",
                "1.0.0",
                Acp1ApprovalState.PRODUCTION_APPROVED,
                contentHash,
                WEIGHT_HASH,
                "cal-2026.07.1",
                "abc1234",
                author,
                reviewer,
                prod,
                SIGNED,
                "SHA256-DETACHED",
                "e".repeat(64));
    }
}

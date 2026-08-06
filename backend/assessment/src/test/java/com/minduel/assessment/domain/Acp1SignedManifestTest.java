package com.minduel.assessment.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Ticket 2371 domain shape for signed ACP-1 manifests. */
final class Acp1SignedManifestTest {
    private static final Instant T = Instant.parse("2026-07-26T12:00:00Z");

    @Test
    void parsesCandidateAliases() {
        assertEquals(Acp1ApprovalState.CANDIDATE, Acp1ApprovalState.parse("candidate_not_production_approved"));
        assertEquals(Acp1ApprovalState.PILOT, Acp1ApprovalState.parse("PILOT"));
        assertEquals(Acp1ApprovalState.CALIBRATED, Acp1ApprovalState.parse("calibrated"));
        assertEquals(Acp1ApprovalState.PRODUCTION_APPROVED, Acp1ApprovalState.parse("PRODUCTION_APPROVED"));
    }

    @Test
    void rejectsAuthorEqualsReviewer() {
        UUID same = UUID.randomUUID();
        assertThrows(
                IllegalArgumentException.class,
                () -> new Acp1SignedManifest(
                        "ACP-1",
                        "0.1",
                        Acp1ApprovalState.CANDIDATE,
                        "a".repeat(64),
                        "b".repeat(64),
                        "cal-0",
                        "abc1234",
                        same,
                        same,
                        null,
                        T,
                        "SHA256-DETACHED",
                        "c".repeat(64)));
    }

    @Test
    void productionRequiresDistinctProductionApprover() {
        UUID author = UUID.randomUUID();
        UUID reviewer = UUID.randomUUID();
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> new Acp1SignedManifest(
                        "ACP-1",
                        "1.0",
                        Acp1ApprovalState.PRODUCTION_APPROVED,
                        "a".repeat(64),
                        "b".repeat(64),
                        "cal-1",
                        "abc1234",
                        author,
                        reviewer,
                        null,
                        T,
                        "SHA256-DETACHED",
                        "c".repeat(64)));
        assertTrue(ex.getMessage().contains("productionApproverId"));
    }

    @Test
    void happyPathCandidate() {
        Acp1SignedManifest m = new Acp1SignedManifest(
                "ACP-1",
                "0.1-candidate",
                Acp1ApprovalState.CANDIDATE,
                "a".repeat(64),
                "b".repeat(64),
                "cal-0",
                "deadbeef",
                UUID.randomUUID(),
                UUID.randomUUID(),
                null,
                T,
                "SHA256-DETACHED",
                "c".repeat(64));
        assertEquals(false, m.isProductionApproved());
        assertEquals("ACP-1", m.assessmentId());
    }
}

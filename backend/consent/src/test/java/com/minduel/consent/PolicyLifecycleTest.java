package com.minduel.consent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.consent.domain.PolicyDocument;
import com.minduel.consent.domain.PolicyLifecycle;
import java.time.Instant;
import java.util.EnumSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Policy lifecycle: draft → review (APPROVED) → active (PUBLISHED) → superseded / retired (KB policy
 * publication).
 */
final class PolicyLifecycleTest {
    private static final Instant NOW = Instant.parse("2026-07-22T17:00:00Z");
    private static final String HASH = "f".repeat(64);

    @Test
    void mapsProductAliasesAndDefinesTransitions() {
        assertEquals(PolicyLifecycle.DRAFT, PolicyLifecycle.parse("DRAFT"));
        assertEquals(PolicyLifecycle.APPROVED, PolicyLifecycle.parse("REVIEW"));
        assertEquals(PolicyLifecycle.PUBLISHED, PolicyLifecycle.parse("ACTIVE"));
        assertEquals(PolicyLifecycle.SUPERSEDED, PolicyLifecycle.parse("SUPERSEDED"));
        assertEquals(PolicyLifecycle.RETIRED, PolicyLifecycle.parse("RETIRED"));

        assertEquals(EnumSet.of(PolicyLifecycle.APPROVED), PolicyLifecycle.DRAFT.allowedTransitions());
        assertTrue(PolicyLifecycle.APPROVED.canTransitionTo(PolicyLifecycle.PUBLISHED));
        assertTrue(PolicyLifecycle.PUBLISHED.canTransitionTo(PolicyLifecycle.SUPERSEDED));
        assertTrue(PolicyLifecycle.PUBLISHED.canTransitionTo(PolicyLifecycle.RETIRED));
        assertTrue(PolicyLifecycle.SUPERSEDED.canTransitionTo(PolicyLifecycle.RETIRED));
        assertTrue(PolicyLifecycle.RETIRED.allowedTransitions().isEmpty());
        assertTrue(PolicyLifecycle.PUBLISHED.isActive());
        assertTrue(PolicyLifecycle.RETIRED.isTerminal());
    }

    @Test
    void coversDraftReviewActiveSupersededAndRetired() {
        UUID creator = UUID.randomUUID();
        UUID approver = UUID.randomUUID();

        PolicyDocument draft = PolicyDocument.draft(UUID.randomUUID(), "TERMS", "1.0", HASH, creator);
        assertEquals(PolicyLifecycle.DRAFT, draft.policyLifecycle());
        assertTrue(draft.publishedAt().isEmpty());

        PolicyDocument review = draft.submitForReview(approver);
        assertEquals(PolicyLifecycle.APPROVED, review.policyLifecycle());
        assertEquals(approver, review.approvedBy().orElseThrow());

        PolicyDocument active = review.activate(NOW.minusSeconds(10), NOW);
        assertEquals(PolicyLifecycle.PUBLISHED, active.policyLifecycle());
        assertTrue(active.policyLifecycle().isActive());
        assertEquals(NOW, active.effectiveAt().orElseThrow());

        PolicyDocument superseded = active.supersede();
        assertEquals(PolicyLifecycle.SUPERSEDED, superseded.policyLifecycle());
        assertFalse(superseded.policyLifecycle().isActive());

        PolicyDocument retired = superseded.retire();
        assertEquals(PolicyLifecycle.RETIRED, retired.policyLifecycle());
        assertTrue(retired.policyLifecycle().isTerminal());
    }

    @Test
    void approvedMayRetireWithoutPublishing() {
        PolicyDocument review = PolicyDocument.draft(UUID.randomUUID(), "PRIVACY", "1.0", HASH, UUID.randomUUID())
                .submitForReview(UUID.randomUUID());
        PolicyDocument retired = review.retire();
        assertEquals(PolicyLifecycle.RETIRED, retired.policyLifecycle());
    }

    @Test
    void rejectsIllegalTransitionsAndSelfApproval() {
        UUID creator = UUID.randomUUID();
        PolicyDocument draft = PolicyDocument.draft(UUID.randomUUID(), "COMMUNITY_RULES", "1.0", HASH, creator);
        assertThrows(IllegalArgumentException.class, () -> draft.submitForReview(creator));
        assertThrows(IllegalStateException.class, draft::supersede);
        assertThrows(IllegalStateException.class, () -> draft.activate(NOW, NOW.plusSeconds(1)));

        PolicyDocument active = draft.submitForReview(UUID.randomUUID()).activate(NOW, NOW.plusSeconds(1));
        assertThrows(IllegalStateException.class, () -> active.submitForReview(UUID.randomUUID()));
        PolicyDocument retired = active.retire();
        assertThrows(IllegalStateException.class, retired::supersede);
        assertThrows(IllegalStateException.class, () -> retired.activate(NOW, NOW.plusSeconds(1)));
    }
}

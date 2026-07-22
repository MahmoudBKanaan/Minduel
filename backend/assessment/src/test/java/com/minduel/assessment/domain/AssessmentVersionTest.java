package com.minduel.assessment.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.assessment.domain.AssessmentVersion.ProductionActivationGate;
import java.time.Instant;
import java.util.EnumSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class AssessmentVersionTest {
    private static final Instant CREATED = Instant.parse("2026-07-24T18:00:00Z");
    private static final String HASH = "c".repeat(64);

    @Test
    void modelsFullLifecycleIncludingInReviewAndSuspended() {
        assertEquals(
                EnumSet.of(
                        AssessmentVersionLifecycle.DRAFT,
                        AssessmentVersionLifecycle.IN_REVIEW,
                        AssessmentVersionLifecycle.APPROVED,
                        AssessmentVersionLifecycle.ACTIVE,
                        AssessmentVersionLifecycle.SUSPENDED,
                        AssessmentVersionLifecycle.RETIRED),
                EnumSet.allOf(AssessmentVersionLifecycle.class));

        AssessmentVersion draft =
                AssessmentVersion.draft(UUID.randomUUID(), "2.0.0", 100, "affinity-v1", HASH, CREATED);
        assertEquals(AssessmentVersionLifecycle.DRAFT, draft.stage());

        AssessmentVersion inReview = draft.submitForReview();
        assertEquals(AssessmentVersionLifecycle.IN_REVIEW, inReview.stage());

        UUID firstReviewer = UUID.randomUUID();
        AssessmentVersion approved = inReview.approve(firstReviewer);
        assertEquals(AssessmentVersionLifecycle.APPROVED, approved.stage());
        assertEquals(firstReviewer, approved.approvedBy());

        UUID author = UUID.randomUUID();
        UUID secondApprover = UUID.randomUUID();
        AssessmentVersion active = approved.activateForProduction(
                new ProductionActivationGate(100, true, true, author, secondApprover, HASH, CREATED.plusSeconds(60)));
        assertEquals(AssessmentVersionLifecycle.ACTIVE, active.stage());
        assertTrue(active.stage().isProductionActive());
        assertEquals(secondApprover, active.approvedBy());

        AssessmentVersion suspended = active.suspend();
        assertEquals(AssessmentVersionLifecycle.SUSPENDED, suspended.stage());
        assertEquals(
                AssessmentVersionLifecycle.ACTIVE,
                suspended.resumeFromSuspension().stage());
        assertEquals(AssessmentVersionLifecycle.RETIRED, active.retire().stage());
    }

    @Test
    void productionActivationRequiresHundredItemsEnArTwoPersonAndImmutableHash() {
        AssessmentVersion approved = AssessmentVersion.draft(
                        UUID.randomUUID(), "2.1.0", 100, "affinity-v1", HASH, CREATED)
                .submitForReview()
                .approve(UUID.randomUUID());

        UUID author = UUID.randomUUID();
        UUID approver = UUID.randomUUID();

        assertThrows(
                IllegalArgumentException.class,
                () -> approved.activateForProduction(
                        new ProductionActivationGate(99, true, true, author, approver, HASH, CREATED.plusSeconds(1))));
        assertThrows(
                IllegalArgumentException.class,
                () -> approved.activateForProduction(new ProductionActivationGate(
                        100, false, true, author, approver, HASH, CREATED.plusSeconds(1))));
        assertThrows(
                IllegalArgumentException.class,
                () -> approved.activateForProduction(new ProductionActivationGate(
                        100, true, false, author, approver, HASH, CREATED.plusSeconds(1))));
        assertThrows(
                IllegalArgumentException.class,
                () -> approved.activateForProduction(
                        new ProductionActivationGate(100, true, true, author, author, HASH, CREATED.plusSeconds(1))));
        assertThrows(
                IllegalArgumentException.class,
                () -> approved.activateForProduction(new ProductionActivationGate(
                        100, true, true, author, approver, "d".repeat(64), CREATED.plusSeconds(1))));

        AssessmentVersion active = approved.activateForProduction(
                new ProductionActivationGate(100, true, true, author, approver, HASH, CREATED.plusSeconds(10)));
        assertEquals(100, active.expectedItems());
        assertEquals(HASH, active.contentHash());
    }

    @Test
    void rejectsIllegalTransitionsAndActiveWithoutGates() {
        AssessmentVersion draft = AssessmentVersion.draft(UUID.randomUUID(), "2.2.0", 50, "affinity-v1", HASH, CREATED);
        assertThrows(IllegalStateException.class, draft::suspend);
        assertThrows(
                IllegalArgumentException.class,
                () -> new AssessmentVersion(
                        UUID.randomUUID(),
                        "2.3.0",
                        "ACTIVE",
                        100,
                        "affinity-v1",
                        HASH,
                        null,
                        CREATED.plusSeconds(1),
                        CREATED));
        assertFalse(AssessmentVersionLifecycle.RETIRED.canTransitionTo(AssessmentVersionLifecycle.ACTIVE));
    }
}

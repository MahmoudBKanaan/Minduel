package com.minduel.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.assessment.domain.AssessmentVersion;
import com.minduel.assessment.domain.AssessmentVersion.ProductionActivationGate;
import com.minduel.assessment.domain.AssessmentVersionLifecycle;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Lifecycle transitions and production activation gates for assessment versions (KB §10.3 / FR-006).
 */
final class AssessmentVersionTest {
    private static final Instant CREATED = Instant.parse("2026-07-27T09:00:00Z");
    private static final String HASH = "a".repeat(64);

    @Test
    void enumeratesFullLifecycle() {
        assertEquals(
                EnumSet.of(
                        AssessmentVersionLifecycle.DRAFT,
                        AssessmentVersionLifecycle.IN_REVIEW,
                        AssessmentVersionLifecycle.APPROVED,
                        AssessmentVersionLifecycle.ACTIVE,
                        AssessmentVersionLifecycle.SUSPENDED,
                        AssessmentVersionLifecycle.RETIRED),
                EnumSet.allOf(AssessmentVersionLifecycle.class));
    }

    @Test
    void happyPathDraftToActiveWithAllGates() {
        UUID author = UUID.randomUUID();
        UUID firstReviewer = UUID.randomUUID();
        UUID productionApprover = UUID.randomUUID();

        AssessmentVersion draft =
                AssessmentVersion.draft(UUID.randomUUID(), "3.0.0", 100, "affinity-v1", HASH, CREATED);
        assertEquals(AssessmentVersionLifecycle.DRAFT, draft.stage());
        assertFalse(draft.stage().isProductionActive());

        AssessmentVersion inReview = draft.submitForReview();
        assertEquals(AssessmentVersionLifecycle.IN_REVIEW, inReview.stage());

        AssessmentVersion approved = inReview.approve(firstReviewer);
        assertEquals(AssessmentVersionLifecycle.APPROVED, approved.stage());
        assertEquals(firstReviewer, approved.approvedBy());

        Instant published = CREATED.plusSeconds(120);
        AssessmentVersion active = approved.activateForProduction(new ProductionActivationGate(
                100, true, true, author, productionApprover, HASH, published));
        assertEquals(AssessmentVersionLifecycle.ACTIVE, active.stage());
        assertTrue(active.stage().isProductionActive());
        assertEquals(productionApprover, active.approvedBy());
        assertEquals(published, active.publishedAt());
        assertEquals(100, active.expectedItems());
        assertEquals(HASH, active.contentHash());
    }

    @Test
    void suspendResumeAndRetireFromActive() {
        AssessmentVersion active = productionActive();

        AssessmentVersion suspended = active.suspend();
        assertEquals(AssessmentVersionLifecycle.SUSPENDED, suspended.stage());
        assertFalse(suspended.stage().isProductionActive());

        AssessmentVersion resumed = suspended.resumeFromSuspension();
        assertEquals(AssessmentVersionLifecycle.ACTIVE, resumed.stage());
        assertTrue(resumed.stage().isProductionActive());

        assertEquals(AssessmentVersionLifecycle.RETIRED, active.retire().stage());
        assertEquals(AssessmentVersionLifecycle.RETIRED, suspended.retire().stage());
        assertEquals(AssessmentVersionLifecycle.RETIRED, resumed.retire().stage());
    }

    @Test
    void inReviewMayReturnToDraftOrRetireWithoutActivation() {
        AssessmentVersion inReview = AssessmentVersion.draft(
                        UUID.randomUUID(), "3.1.0", 100, "affinity-v1", HASH, CREATED)
                .submitForReview();
        assertTrue(inReview.stage().canTransitionTo(AssessmentVersionLifecycle.DRAFT));
        assertTrue(inReview.stage().canTransitionTo(AssessmentVersionLifecycle.RETIRED));
        // Domain exposes retire from any allowed stage
        assertEquals(AssessmentVersionLifecycle.RETIRED, inReview.retire().stage());
    }

    @Test
    void approvedMayReturnToInReviewOrRetire() {
        AssessmentVersion approved = AssessmentVersion.draft(
                        UUID.randomUUID(), "3.2.0", 100, "affinity-v1", HASH, CREATED)
                .submitForReview()
                .approve(UUID.randomUUID());
        assertTrue(approved.stage().canTransitionTo(AssessmentVersionLifecycle.IN_REVIEW));
        assertTrue(approved.stage().canTransitionTo(AssessmentVersionLifecycle.ACTIVE));
        assertEquals(AssessmentVersionLifecycle.RETIRED, approved.retire().stage());
    }

    @ParameterizedTest(name = "{0} → {1} allowed={2}")
    @MethodSource("transitionMatrix")
    void enforcesAllowedTransitionsOnly(
            AssessmentVersionLifecycle from, AssessmentVersionLifecycle to, boolean allowed) {
        assertEquals(allowed, from.canTransitionTo(to));
    }

    static Stream<Arguments> transitionMatrix() {
        return Stream.of(
                // DRAFT
                Arguments.of(AssessmentVersionLifecycle.DRAFT, AssessmentVersionLifecycle.IN_REVIEW, true),
                Arguments.of(AssessmentVersionLifecycle.DRAFT, AssessmentVersionLifecycle.RETIRED, true),
                Arguments.of(AssessmentVersionLifecycle.DRAFT, AssessmentVersionLifecycle.APPROVED, false),
                Arguments.of(AssessmentVersionLifecycle.DRAFT, AssessmentVersionLifecycle.ACTIVE, false),
                Arguments.of(AssessmentVersionLifecycle.DRAFT, AssessmentVersionLifecycle.SUSPENDED, false),
                // IN_REVIEW
                Arguments.of(AssessmentVersionLifecycle.IN_REVIEW, AssessmentVersionLifecycle.APPROVED, true),
                Arguments.of(AssessmentVersionLifecycle.IN_REVIEW, AssessmentVersionLifecycle.DRAFT, true),
                Arguments.of(AssessmentVersionLifecycle.IN_REVIEW, AssessmentVersionLifecycle.RETIRED, true),
                Arguments.of(AssessmentVersionLifecycle.IN_REVIEW, AssessmentVersionLifecycle.ACTIVE, false),
                // APPROVED
                Arguments.of(AssessmentVersionLifecycle.APPROVED, AssessmentVersionLifecycle.ACTIVE, true),
                Arguments.of(AssessmentVersionLifecycle.APPROVED, AssessmentVersionLifecycle.IN_REVIEW, true),
                Arguments.of(AssessmentVersionLifecycle.APPROVED, AssessmentVersionLifecycle.RETIRED, true),
                Arguments.of(AssessmentVersionLifecycle.APPROVED, AssessmentVersionLifecycle.DRAFT, false),
                // ACTIVE
                Arguments.of(AssessmentVersionLifecycle.ACTIVE, AssessmentVersionLifecycle.SUSPENDED, true),
                Arguments.of(AssessmentVersionLifecycle.ACTIVE, AssessmentVersionLifecycle.RETIRED, true),
                Arguments.of(AssessmentVersionLifecycle.ACTIVE, AssessmentVersionLifecycle.APPROVED, false),
                Arguments.of(AssessmentVersionLifecycle.ACTIVE, AssessmentVersionLifecycle.DRAFT, false),
                // SUSPENDED
                Arguments.of(AssessmentVersionLifecycle.SUSPENDED, AssessmentVersionLifecycle.ACTIVE, true),
                Arguments.of(AssessmentVersionLifecycle.SUSPENDED, AssessmentVersionLifecycle.RETIRED, true),
                Arguments.of(AssessmentVersionLifecycle.SUSPENDED, AssessmentVersionLifecycle.IN_REVIEW, false),
                // RETIRED terminal
                Arguments.of(AssessmentVersionLifecycle.RETIRED, AssessmentVersionLifecycle.ACTIVE, false),
                Arguments.of(AssessmentVersionLifecycle.RETIRED, AssessmentVersionLifecycle.DRAFT, false),
                Arguments.of(AssessmentVersionLifecycle.RETIRED, AssessmentVersionLifecycle.SUSPENDED, false));
    }

    @Test
    void illegalTransitionMethodsThrow() {
        AssessmentVersion draft =
                AssessmentVersion.draft(UUID.randomUUID(), "3.3.0", 50, "affinity-v1", HASH, CREATED);
        assertThrows(IllegalStateException.class, draft::suspend);
        assertThrows(IllegalStateException.class, draft::resumeFromSuspension);
        assertThrows(IllegalStateException.class, () -> draft.approve(UUID.randomUUID()));

        AssessmentVersion inReview = draft.submitForReview();
        assertThrows(IllegalStateException.class, inReview::suspend);
        assertThrows(
                IllegalStateException.class,
                () -> inReview.activateForProduction(validGate(UUID.randomUUID(), UUID.randomUUID())));

        AssessmentVersion approved = inReview.approve(UUID.randomUUID());
        assertThrows(IllegalStateException.class, approved::suspend);
        assertThrows(IllegalStateException.class, approved::resumeFromSuspension);

        AssessmentVersion active = approved.activateForProduction(validGate(UUID.randomUUID(), UUID.randomUUID()));
        assertThrows(IllegalStateException.class, () -> active.approve(UUID.randomUUID()));
        assertThrows(IllegalStateException.class, active::submitForReview);

        AssessmentVersion retired = active.retire();
        assertThrows(IllegalStateException.class, retired::submitForReview);
        assertThrows(IllegalStateException.class, retired::suspend);
        assertThrows(IllegalStateException.class, retired::resumeFromSuspension);
        assertThrows(IllegalStateException.class, retired::retire);
        assertTrue(retired.stage().allowedTransitions().isEmpty());
    }

    @Test
    void activationRequiresExactlyHundredItems() {
        AssessmentVersion approved = approvedVersion();
        UUID author = UUID.randomUUID();
        UUID approver = UUID.randomUUID();
        assertThrows(
                IllegalArgumentException.class,
                () -> approved.activateForProduction(new ProductionActivationGate(
                        99, true, true, author, approver, HASH, CREATED.plusSeconds(1))));
        assertThrows(
                IllegalArgumentException.class,
                () -> approved.activateForProduction(new ProductionActivationGate(
                        101, true, true, author, approver, HASH, CREATED.plusSeconds(1))));
    }

    @Test
    void activationRequiresEnglishAndArabicLocalisation() {
        AssessmentVersion approved = approvedVersion();
        UUID author = UUID.randomUUID();
        UUID approver = UUID.randomUUID();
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
                () -> approved.activateForProduction(new ProductionActivationGate(
                        100, false, false, author, approver, HASH, CREATED.plusSeconds(1))));
    }

    @Test
    void activationRequiresTwoPersonApprovalAuthorNotApprover() {
        AssessmentVersion approved = approvedVersion();
        UUID same = UUID.randomUUID();
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> approved.activateForProduction(new ProductionActivationGate(
                        100, true, true, same, same, HASH, CREATED.plusSeconds(1))));
        assertTrue(ex.getMessage().toLowerCase().contains("two-person")
                || ex.getMessage().toLowerCase().contains("distinct"));
    }

    @Test
    void activationRequiresImmutableContentHashMatch() {
        AssessmentVersion approved = approvedVersion();
        UUID author = UUID.randomUUID();
        UUID approver = UUID.randomUUID();
        assertThrows(
                IllegalArgumentException.class,
                () -> approved.activateForProduction(new ProductionActivationGate(
                        100, true, true, author, approver, "b".repeat(64), CREATED.plusSeconds(1))));
    }

    @Test
    void activeConstructorRequiresApprovalPublicationAndHundredItems() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AssessmentVersion(
                        UUID.randomUUID(),
                        "3.4.0",
                        "ACTIVE",
                        100,
                        "affinity-v1",
                        HASH,
                        null,
                        CREATED.plusSeconds(1),
                        CREATED));
        assertThrows(
                IllegalArgumentException.class,
                () -> new AssessmentVersion(
                        UUID.randomUUID(),
                        "3.4.1",
                        "ACTIVE",
                        100,
                        "affinity-v1",
                        HASH,
                        UUID.randomUUID(),
                        null,
                        CREATED));
        assertThrows(
                IllegalArgumentException.class,
                () -> new AssessmentVersion(
                        UUID.randomUUID(),
                        "3.4.2",
                        "ACTIVE",
                        50,
                        "affinity-v1",
                        HASH,
                        UUID.randomUUID(),
                        CREATED.plusSeconds(1),
                        CREATED));
    }

    @Test
    void approvedConstructorRequiresApprovedBy() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AssessmentVersion(
                        UUID.randomUUID(),
                        "3.5.0",
                        "APPROVED",
                        100,
                        "affinity-v1",
                        HASH,
                        null,
                        null,
                        CREATED));
    }

    @Test
    void activationOnlyFromApprovedStage() {
        AssessmentVersion draft =
                AssessmentVersion.draft(UUID.randomUUID(), "3.6.0", 100, "affinity-v1", HASH, CREATED);
        assertThrows(
                IllegalStateException.class,
                () -> draft.activateForProduction(validGate(UUID.randomUUID(), UUID.randomUUID())));
        AssessmentVersion inReview = draft.submitForReview();
        assertThrows(
                IllegalStateException.class,
                () -> inReview.activateForProduction(validGate(UUID.randomUUID(), UUID.randomUUID())));
        AssessmentVersion active = productionActive();
        assertThrows(
                IllegalStateException.class,
                () -> active.activateForProduction(validGate(UUID.randomUUID(), UUID.randomUUID())));
    }

    @Test
    void successfulActivationSetsAllProductionFields() {
        AssessmentVersion approved = approvedVersion();
        UUID author = UUID.randomUUID();
        UUID approver = UUID.randomUUID();
        Instant published = CREATED.plusSeconds(30);
        AssessmentVersion active =
                approved.activateForProduction(new ProductionActivationGate(100, true, true, author, approver, HASH, published));
        assertNotNull(active.approvedBy());
        assertNotNull(active.publishedAt());
        assertEquals(AssessmentVersion.PRODUCTION_ITEM_COUNT, active.expectedItems());
        assertEquals(Set.of(AssessmentVersionLifecycle.SUSPENDED, AssessmentVersionLifecycle.RETIRED),
                active.stage().allowedTransitions());
    }

    private static AssessmentVersion approvedVersion() {
        return AssessmentVersion.draft(UUID.randomUUID(), "3.9.0", 100, "affinity-v1", HASH, CREATED)
                .submitForReview()
                .approve(UUID.randomUUID());
    }

    private static AssessmentVersion productionActive() {
        UUID author = UUID.randomUUID();
        UUID approver = UUID.randomUUID();
        return approvedVersion()
                .activateForProduction(new ProductionActivationGate(
                        100, true, true, author, approver, HASH, CREATED.plusSeconds(60)));
    }

    private static ProductionActivationGate validGate(UUID author, UUID approver) {
        return new ProductionActivationGate(100, true, true, author, approver, HASH, CREATED.plusSeconds(1));
    }
}

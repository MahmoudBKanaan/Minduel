package com.minduel.matchmaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.QuestionCandidate;
import com.minduel.matchmaking.application.QuestionEligibilityFilter;
import com.minduel.matchmaking.application.QuestionEligibilityFilter.DenialReason;
import com.minduel.matchmaking.application.QuestionEligibilityFilter.EligibilityContext;
import com.minduel.matchmaking.application.QuestionEligibilityFilter.EligibilityOutcome;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Question eligibility hard filters (KB §12.4 / BR-013): language, lifecycle, boundaries, repeats,
 * recent exposure.
 */
final class QuestionEligibilityFilterTest {
    private final UUID competitionId = UUID.randomUUID();

    @Test
    void languageMustMatchBattlePartition() {
        QuestionCandidate ar = base("ar", true, true, true, true, Set.of());
        EligibilityOutcome o = QuestionEligibilityFilter.evaluate(ar, ctx(Set.of(), Set.of(), 5), false);
        assertFalse(o.allowed());
        assertEquals(DenialReason.LANGUAGE_MISMATCH, o.reason());

        QuestionCandidate en = base("en", true, true, true, true, Set.of());
        assertTrue(QuestionEligibilityFilter.evaluate(en, ctx(Set.of(), Set.of(), 5), false).allowed());
    }

    @Test
    void lifecycleRequiresActiveExactVersionMembershipSafetyAndScoringGuidance() {
        assertDeny(base("en", false, true, true, true, Set.of()), DenialReason.NOT_ACTIVE_VERSION);
        assertDeny(base("en", true, false, true, true, Set.of()), DenialReason.NOT_IN_COMPETITION);
        assertDeny(base("en", true, true, false, true, Set.of()), DenialReason.SAFETY_INCOMPATIBLE);
        assertDeny(base("en", true, true, true, false, Set.of()), DenialReason.SCORING_GUIDANCE_MISSING);
    }

    @Test
    void bothParticipantBoundariesMustBeCompatible() {
        QuestionCandidate q = base("en", true, true, true, true, Set.of("self-harm"));
        EligibilityContext aBlocks = new EligibilityContext(
                "en",
                competitionId,
                Set.of("self-harm"),
                Set.of(),
                Set.of(),
                Set.of(),
                Set.of(),
                5);
        assertEquals(
                DenialReason.BOUNDARY_INCOMPATIBLE,
                QuestionEligibilityFilter.evaluate(q, aBlocks, false).reason());

        EligibilityContext bBlocks = new EligibilityContext(
                "en",
                competitionId,
                Set.of(),
                Set.of("self-harm"),
                Set.of(),
                Set.of(),
                Set.of(),
                5);
        assertEquals(
                DenialReason.BOUNDARY_INCOMPATIBLE,
                QuestionEligibilityFilter.evaluate(q, bBlocks, false).reason());

        EligibilityContext bothOk = new EligibilityContext(
                "en", competitionId, Set.of("other"), Set.of("other"), Set.of(), Set.of(), Set.of(), 5);
        assertTrue(QuestionEligibilityFilter.evaluate(q, bothOk, false).allowed());
    }

    @Test
    void rejectsRepeatQuestionOrVersionInBattleSet() {
        QuestionCandidate q = base("en", true, true, true, true, Set.of());
        EligibilityContext byVersion = new EligibilityContext(
                "en",
                competitionId,
                Set.of(),
                Set.of(),
                Set.of(),
                Set.of(q.questionVersionId()),
                Set.of(),
                5);
        assertEquals(
                DenialReason.DUPLICATE_IN_SET,
                QuestionEligibilityFilter.evaluate(q, byVersion, false).reason());

        EligibilityContext byQuestion = new EligibilityContext(
                "en",
                competitionId,
                Set.of(),
                Set.of(),
                Set.of(q.questionId()),
                Set.of(),
                Set.of(),
                5);
        assertEquals(
                DenialReason.DUPLICATE_IN_SET,
                QuestionEligibilityFilter.evaluate(q, byQuestion, false).reason());
    }

    @Test
    void recentExposureExcludedWhenEnoughAlternativesRemain() {
        QuestionCandidate recent = base("en", true, true, true, true, Set.of());
        QuestionCandidate a = base("en", true, true, true, true, Set.of());
        QuestionCandidate b = base("en", true, true, true, true, Set.of());
        QuestionCandidate c = base("en", true, true, true, true, Set.of());

        EligibilityContext enough = new EligibilityContext(
                "en",
                competitionId,
                Set.of(),
                Set.of(),
                Set.of(),
                Set.of(),
                Set.of(recent.questionId()),
                3);
        List<QuestionCandidate> filtered =
                QuestionEligibilityFilter.filterAll(List.of(recent, a, b, c), enough);
        assertEquals(3, filtered.size());
        assertFalse(filtered.stream().anyMatch(q -> q.questionId().equals(recent.questionId())));

        EligibilityOutcome direct =
                QuestionEligibilityFilter.evaluate(recent, enough, true);
        assertEquals(DenialReason.RECENTLY_EXPOSED, direct.reason());
    }

    @Test
    void recentExposureKeptWhenPoolWouldBeTooSmall() {
        QuestionCandidate recent = base("en", true, true, true, true, Set.of());
        QuestionCandidate onlyOther = base("en", true, true, true, true, Set.of());
        EligibilityContext tight = new EligibilityContext(
                "en",
                competitionId,
                Set.of(),
                Set.of(),
                Set.of(),
                Set.of(),
                Set.of(recent.questionId()),
                10);
        List<QuestionCandidate> filtered =
                QuestionEligibilityFilter.filterAll(List.of(recent, onlyOther), tight);
        assertTrue(filtered.stream().anyMatch(q -> q.questionId().equals(recent.questionId())));
    }

    private void assertDeny(QuestionCandidate q, DenialReason reason) {
        EligibilityOutcome o = QuestionEligibilityFilter.evaluate(q, ctx(Set.of(), Set.of(), 5), false);
        assertFalse(o.allowed());
        assertEquals(reason, o.reason());
    }

    private EligibilityContext ctx(Set<UUID> selectedVersions, Set<UUID> recent, int minPool) {
        return new EligibilityContext(
                "en",
                competitionId,
                Set.of(),
                Set.of(),
                Set.of(),
                selectedVersions,
                recent,
                minPool);
    }

    private static QuestionCandidate base(
            String language,
            boolean active,
            boolean membership,
            boolean safety,
            boolean guidance,
            Set<String> boundaries) {
        return new QuestionCandidate(
                UUID.randomUUID(),
                UUID.randomUUID(),
                language,
                active,
                membership,
                safety,
                guidance,
                boundaries,
                3,
                List.of("general"),
                filled(new BigDecimal("0.4")),
                new BigDecimal("0.5"));
    }

    private static BigDecimal[] filled(BigDecimal v) {
        BigDecimal[] a = new BigDecimal[32];
        Arrays.fill(a, v);
        return a;
    }
}

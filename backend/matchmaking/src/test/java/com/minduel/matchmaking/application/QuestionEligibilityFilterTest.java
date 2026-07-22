package com.minduel.matchmaking.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.QuestionEligibilityFilter.DenialReason;
import com.minduel.matchmaking.application.QuestionEligibilityFilter.EligibilityContext;
import com.minduel.matchmaking.application.QuestionEligibilityFilter.EligibilityOutcome;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class QuestionEligibilityFilterTest {

    private final UUID competitionId = UUID.randomUUID();

    @Test
    void allowsFullyEligibleQuestion() {
        QuestionCandidate q = eligible("en", Set.of());
        EligibilityOutcome o = QuestionEligibilityFilter.evaluate(q, context(Set.of(), Set.of(), 5), false);
        assertTrue(o.allowed());
    }

    @Test
    void requiresActiveExactVersionLanguageMembershipSafetyAndGuidance() {
        assertDenied(
                mutate(
                        eligible("en", Set.of()),
                        c -> new QuestionCandidate(
                                c.questionVersionId(),
                                c.questionId(),
                                c.language(),
                                false,
                                c.membershipInCompetition(),
                                c.safetyCompatible(),
                                c.hasScoringGuidance(),
                                c.contentBoundaries(),
                                c.difficultyBand(),
                                c.topicTags(),
                                c.affinityTarget(),
                                c.novelty())),
                DenialReason.NOT_ACTIVE_VERSION);

        assertDenied(eligible("ar", Set.of()), DenialReason.LANGUAGE_MISMATCH);

        assertDenied(
                mutate(
                        eligible("en", Set.of()),
                        c -> new QuestionCandidate(
                                c.questionVersionId(),
                                c.questionId(),
                                c.language(),
                                true,
                                false,
                                true,
                                true,
                                c.contentBoundaries(),
                                c.difficultyBand(),
                                c.topicTags(),
                                c.affinityTarget(),
                                c.novelty())),
                DenialReason.NOT_IN_COMPETITION);

        assertDenied(
                mutate(
                        eligible("en", Set.of()),
                        c -> new QuestionCandidate(
                                c.questionVersionId(),
                                c.questionId(),
                                c.language(),
                                true,
                                true,
                                false,
                                true,
                                c.contentBoundaries(),
                                c.difficultyBand(),
                                c.topicTags(),
                                c.affinityTarget(),
                                c.novelty())),
                DenialReason.SAFETY_INCOMPATIBLE);

        assertDenied(
                mutate(
                        eligible("en", Set.of()),
                        c -> new QuestionCandidate(
                                c.questionVersionId(),
                                c.questionId(),
                                c.language(),
                                true,
                                true,
                                true,
                                false,
                                c.contentBoundaries(),
                                c.difficultyBand(),
                                c.topicTags(),
                                c.affinityTarget(),
                                c.novelty())),
                DenialReason.SCORING_GUIDANCE_MISSING);
    }

    @Test
    void requiresBothParticipantsBoundaries() {
        QuestionCandidate q = eligible("en", Set.of("violence"));
        EligibilityContext ctx = new EligibilityContext(
                "en", competitionId, Set.of("violence"), Set.of(), Set.of(), Set.of(), Set.of(), 5);
        assertEquals(
                DenialReason.BOUNDARY_INCOMPATIBLE,
                QuestionEligibilityFilter.evaluate(q, ctx, false).reason());

        EligibilityContext ok = new EligibilityContext(
                "en", competitionId, Set.of("other"), Set.of("other"), Set.of(), Set.of(), Set.of(), 5);
        assertTrue(QuestionEligibilityFilter.evaluate(q, ok, false).allowed());
    }

    @Test
    void rejectsDuplicatesInSet() {
        QuestionCandidate q = eligible("en", Set.of());
        EligibilityContext ctx = new EligibilityContext(
                "en", competitionId, Set.of(), Set.of(), Set.of(q.questionId()), Set.of(), Set.of(), 5);
        assertEquals(
                DenialReason.DUPLICATE_IN_SET,
                QuestionEligibilityFilter.evaluate(q, ctx, false).reason());
    }

    @Test
    void recentExposureAppliedOnlyWhenEnoughAlternatives() {
        QuestionCandidate recent = eligible("en", Set.of());
        QuestionCandidate alt1 = eligible("en", Set.of());
        QuestionCandidate alt2 = eligible("en", Set.of());
        EligibilityContext ctx = new EligibilityContext(
                "en", competitionId, Set.of(), Set.of(), Set.of(), Set.of(), Set.of(recent.questionId()), 2);

        List<QuestionCandidate> filtered = QuestionEligibilityFilter.filterAll(List.of(recent, alt1, alt2), ctx);
        assertEquals(2, filtered.size());
        assertFalse(filtered.contains(recent));

        // Not enough alternatives → keep recent.
        EligibilityContext tight = new EligibilityContext(
                "en", competitionId, Set.of(), Set.of(), Set.of(), Set.of(), Set.of(recent.questionId()), 10);
        List<QuestionCandidate> kept = QuestionEligibilityFilter.filterAll(List.of(recent, alt1), tight);
        assertTrue(kept.contains(recent));
    }

    private void assertDenied(QuestionCandidate q, DenialReason reason) {
        EligibilityOutcome o = QuestionEligibilityFilter.evaluate(q, context(Set.of(), Set.of(), 5), false);
        assertFalse(o.allowed());
        assertEquals(reason, o.reason());
    }

    private EligibilityContext context(Set<UUID> selected, Set<UUID> recent, int minPool) {
        return new EligibilityContext("en", competitionId, Set.of(), Set.of(), selected, Set.of(), recent, minPool);
    }

    private QuestionCandidate eligible(String language, Set<String> boundaries) {
        return new QuestionCandidate(
                UUID.randomUUID(),
                UUID.randomUUID(),
                language,
                true,
                true,
                true,
                true,
                boundaries,
                3,
                List.of("topic-a"),
                filled(new BigDecimal("0.5")),
                new BigDecimal("0.5"));
    }

    private static QuestionCandidate mutate(
            QuestionCandidate base, java.util.function.Function<QuestionCandidate, QuestionCandidate> fn) {
        return fn.apply(base);
    }

    private static BigDecimal[] filled(BigDecimal v) {
        BigDecimal[] a = new BigDecimal[32];
        Arrays.fill(a, v);
        return a;
    }
}

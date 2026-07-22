package com.minduel.matchmaking.application;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Hard eligibility for battle question selection (KB §12.4 steps 1–3 / BR-013).
 *
 * <p>Requires active exact language/version, competition membership, safety compatibility, scoring
 * guidance, compatibility with <em>both</em> participants' content boundaries, no duplicate
 * question/version in the battle set, and recent-exposure exclusion when enough alternatives exist.
 */
public final class QuestionEligibilityFilter {
    public enum DenialReason {
        NOT_ACTIVE_VERSION,
        LANGUAGE_MISMATCH,
        NOT_IN_COMPETITION,
        SAFETY_INCOMPATIBLE,
        SCORING_GUIDANCE_MISSING,
        BOUNDARY_INCOMPATIBLE,
        DUPLICATE_IN_SET,
        RECENTLY_EXPOSED,
        NOT_ALLOWED
    }

    public record EligibilityContext(
            String battleLanguage,
            UUID competitionVersionId,
            Set<String> participantABoundaries,
            Set<String> participantBBoundaries,
            Set<UUID> alreadySelectedQuestionIds,
            Set<UUID> alreadySelectedQuestionVersionIds,
            Set<UUID> recentlyExposedQuestionIdsForEitherParticipant,
            int minimumPoolAfterRecentExposure) {
        public EligibilityContext {
            Objects.requireNonNull(battleLanguage, "battleLanguage");
            battleLanguage = battleLanguage.strip().toLowerCase();
            if (!battleLanguage.equals("en") && !battleLanguage.equals("ar")) {
                throw new IllegalArgumentException("battleLanguage must be en or ar");
            }
            Objects.requireNonNull(competitionVersionId, "competitionVersionId");
            participantABoundaries =
                    Set.copyOf(Objects.requireNonNull(participantABoundaries, "participantABoundaries"));
            participantBBoundaries =
                    Set.copyOf(Objects.requireNonNull(participantBBoundaries, "participantBBoundaries"));
            alreadySelectedQuestionIds =
                    Set.copyOf(Objects.requireNonNull(alreadySelectedQuestionIds, "alreadySelectedQuestionIds"));
            alreadySelectedQuestionVersionIds = Set.copyOf(Objects.requireNonNull(
                    alreadySelectedQuestionVersionIds, "alreadySelectedQuestionVersionIds"));
            recentlyExposedQuestionIdsForEitherParticipant = Set.copyOf(Objects.requireNonNull(
                    recentlyExposedQuestionIdsForEitherParticipant,
                    "recentlyExposedQuestionIdsForEitherParticipant"));
            if (minimumPoolAfterRecentExposure < 0) {
                throw new IllegalArgumentException("minimumPoolAfterRecentExposure must be non-negative");
            }
        }
    }

    public record EligibilityOutcome(boolean allowed, DenialReason reason) {
        public static EligibilityOutcome allow() {
            return new EligibilityOutcome(true, null);
        }

        public static EligibilityOutcome deny(DenialReason reason) {
            return new EligibilityOutcome(false, Objects.requireNonNull(reason, "reason"));
        }
    }

    private QuestionEligibilityFilter() {}

    /**
     * Evaluates a single candidate. {@code applyRecentExposure} should be true when the remaining
     * pool after excluding recent exposure still meets the minimum size rule.
     */
    public static EligibilityOutcome evaluate(
            QuestionCandidate candidate, EligibilityContext context, boolean applyRecentExposure) {
        Objects.requireNonNull(candidate, "candidate");
        Objects.requireNonNull(context, "context");

        if (!candidate.activeExactVersion()) {
            return EligibilityOutcome.deny(DenialReason.NOT_ACTIVE_VERSION);
        }
        if (!context.battleLanguage().equals(candidate.language())) {
            return EligibilityOutcome.deny(DenialReason.LANGUAGE_MISMATCH);
        }
        if (!candidate.membershipInCompetition()) {
            return EligibilityOutcome.deny(DenialReason.NOT_IN_COMPETITION);
        }
        if (!candidate.safetyCompatible()) {
            return EligibilityOutcome.deny(DenialReason.SAFETY_INCOMPATIBLE);
        }
        if (!candidate.hasScoringGuidance()) {
            return EligibilityOutcome.deny(DenialReason.SCORING_GUIDANCE_MISSING);
        }
        if (!compatibleWithBothBoundaries(
                candidate.contentBoundaries(),
                context.participantABoundaries(),
                context.participantBBoundaries())) {
            return EligibilityOutcome.deny(DenialReason.BOUNDARY_INCOMPATIBLE);
        }
        if (context.alreadySelectedQuestionVersionIds().contains(candidate.questionVersionId())
                || context.alreadySelectedQuestionIds().contains(candidate.questionId())) {
            return EligibilityOutcome.deny(DenialReason.DUPLICATE_IN_SET);
        }
        if (applyRecentExposure
                && context.recentlyExposedQuestionIdsForEitherParticipant()
                        .contains(candidate.questionId())) {
            return EligibilityOutcome.deny(DenialReason.RECENTLY_EXPOSED);
        }
        return EligibilityOutcome.allow();
    }

    /**
     * Filters the pool. Recent exposure is applied only when enough alternatives remain (KB §12.4
     * step 3).
     */
    public static List<QuestionCandidate> filterAll(
            List<QuestionCandidate> candidates, EligibilityContext context) {
        Objects.requireNonNull(candidates, "candidates");
        Objects.requireNonNull(context, "context");

        List<QuestionCandidate> base = new ArrayList<>();
        for (QuestionCandidate c : candidates) {
            if (evaluate(c, context, false).allowed()) {
                base.add(c);
            }
        }

        List<QuestionCandidate> withoutRecent = new ArrayList<>();
        for (QuestionCandidate c : base) {
            if (!context.recentlyExposedQuestionIdsForEitherParticipant().contains(c.questionId())) {
                withoutRecent.add(c);
            }
        }

        if (withoutRecent.size() >= context.minimumPoolAfterRecentExposure()) {
            return List.copyOf(withoutRecent);
        }
        // Insufficient alternatives — keep recently exposed rather than under-fill the set.
        return List.copyOf(base);
    }

    /**
     * Both participants' boundaries must be respected: candidate must not require a boundary tag
     * that either participant rejects. Empty participant boundary set means no extra restrictions.
     * Candidate boundaries are content warnings; if participant listed a boundary as excluded, deny.
     */
    static boolean compatibleWithBothBoundaries(
            Set<String> questionBoundaries, Set<String> boundariesA, Set<String> boundariesB) {
        // Convention: participant boundary sets are "excluded topics/warnings". Question must not
        // include any excluded tag for either participant.
        for (String tag : questionBoundaries) {
            if (boundariesA.contains(tag) || boundariesB.contains(tag)) {
                return false;
            }
        }
        return true;
    }

    /** Convenience: empty selection / exposure context for first-pass competition pool sizing. */
    public static EligibilityContext emptySelectionContext(
            String language,
            UUID competitionVersionId,
            Set<String> boundariesA,
            Set<String> boundariesB,
            Set<UUID> recentExposures,
            int minPoolAfterRecent) {
        return new EligibilityContext(
                language,
                competitionVersionId,
                boundariesA,
                boundariesB,
                Set.of(),
                Set.of(),
                recentExposures,
                minPoolAfterRecent);
    }
}

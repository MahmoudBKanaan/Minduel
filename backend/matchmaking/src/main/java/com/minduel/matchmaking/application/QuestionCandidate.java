package com.minduel.matchmaking.application;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Catalogue question version snapshot for battle set generation (KB §12.4 / BR-013).
 */
public record QuestionCandidate(
        UUID questionVersionId,
        UUID questionId,
        String language,
        boolean activeExactVersion,
        boolean membershipInCompetition,
        boolean safetyCompatible,
        boolean hasScoringGuidance,
        Set<String> contentBoundaries,
        int difficultyBand,
        List<String> topicTags,
        BigDecimal[] affinityTarget,
        BigDecimal novelty) {
    public QuestionCandidate {
        Objects.requireNonNull(questionVersionId, "questionVersionId");
        Objects.requireNonNull(questionId, "questionId");
        Objects.requireNonNull(language, "language");
        language = language.strip().toLowerCase(java.util.Locale.ROOT);
        if (!language.equals("en") && !language.equals("ar")) {
            throw new IllegalArgumentException("language must be en or ar");
        }
        contentBoundaries = Set.copyOf(Objects.requireNonNull(contentBoundaries, "contentBoundaries"));
        if (difficultyBand < 1 || difficultyBand > 5) {
            throw new IllegalArgumentException("difficultyBand must be 1..5");
        }
        topicTags = List.copyOf(Objects.requireNonNull(topicTags, "topicTags"));
        Objects.requireNonNull(affinityTarget, "affinityTarget");
        if (affinityTarget.length != 32) {
            throw new IllegalArgumentException("affinityTarget must have length 32");
        }
        affinityTarget = affinityTarget.clone();
        Objects.requireNonNull(novelty, "novelty");
        if (novelty.compareTo(BigDecimal.ZERO) < 0 || novelty.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("novelty must be in [0, 1]");
        }
    }

    @Override
    public BigDecimal[] affinityTarget() {
        return affinityTarget.clone();
    }
}

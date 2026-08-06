package com.minduel.matchmaking.application.port;

import com.minduel.matchmaking.application.CompetitionScoreCalculator.AvailabilityBucket;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Catalogue-backed competition candidates for post-match recommendation (KB §12 / FR-017 / BR-011).
 */
public interface CompetitionRecommendationPort {
    /**
     * Active, language-matched competitions that already passed catalogue lifecycle checks.
     * Caller still applies pair hard filters and scoring.
     */
    List<CompetitionOption> listRecommendable(String language, UUID pairAccountA, UUID pairAccountB);

    /** Approved neutral fallback competition for the language partition when diversity cannot fill four. */
    Optional<CompetitionOption> approvedNeutralFallback(String language);

    record CompetitionOption(
            UUID competitionVersionId,
            String language,
            BigDecimal[] competitionVector,
            BigDecimal novelty,
            BigDecimal historicalQuality,
            AvailabilityBucket availability,
            BigDecimal seenPenalty,
            boolean hardBoundaryExclusion,
            boolean hardSafetyExclusion,
            int eligibleActiveQuestionCount) {
        public CompetitionOption {
            java.util.Objects.requireNonNull(competitionVersionId, "competitionVersionId");
            java.util.Objects.requireNonNull(language, "language");
            java.util.Objects.requireNonNull(competitionVector, "competitionVector");
            java.util.Objects.requireNonNull(novelty, "novelty");
            java.util.Objects.requireNonNull(historicalQuality, "historicalQuality");
            java.util.Objects.requireNonNull(availability, "availability");
            java.util.Objects.requireNonNull(seenPenalty, "seenPenalty");
            competitionVector = competitionVector.clone();
        }

        @Override
        public BigDecimal[] competitionVector() {
            return competitionVector.clone();
        }
    }
}

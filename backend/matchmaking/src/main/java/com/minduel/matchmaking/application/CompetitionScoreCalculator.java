package com.minduel.matchmaking.application;

import com.minduel.matchmaking.application.CompetitionAlignment.AlignmentResult;
import com.minduel.matchmaking.application.PairCentroidCalculator.PairCentroid;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Competition recommendation score (KB §12.2).
 *
 * <pre>
 * competitionScore =
 *   0.60 × cosine(pairCentroid, competitionVector)
 * + 0.15 × combinedInterestRelevance
 * + 0.10 × novelty
 * + 0.10 × historicalQuality
 * + 0.05 × currentAvailability
 * − seenPenalty − boundaryPenalty − safetyPenalty
 * </pre>
 *
 * <p>Boundary and safety exclusions are <em>hard filters</em>, not soft penalties only — when they
 * fail, the competition is ineligible (score unavailable). Availability is bucketed so no
 * identifiable waiting participant is revealed.
 */
public final class CompetitionScoreCalculator {
    public static final MathContext MATH = MathContext.DECIMAL64;
    public static final int SCALE = 6;
    public static final RoundingMode ROUNDING = RoundingMode.HALF_EVEN;

    public static final BigDecimal WEIGHT_ALIGNMENT = new BigDecimal("0.60");
    public static final BigDecimal WEIGHT_INTEREST = new BigDecimal("0.15");
    public static final BigDecimal WEIGHT_NOVELTY = new BigDecimal("0.10");
    public static final BigDecimal WEIGHT_HISTORICAL = new BigDecimal("0.10");
    public static final BigDecimal WEIGHT_AVAILABILITY = new BigDecimal("0.05");

    /** Minimum active eligible questions required for a competition to be recommendable. */
    public static final int MIN_ELIGIBLE_QUESTIONS = 10;

    public enum AvailabilityBucket {
        EMPTY,
        LOW,
        MEDIUM,
        HIGH
    }

    private CompetitionScoreCalculator() {}

    public record CompetitionScoreInput(
            PairCentroid pairCentroid,
            BigDecimal[] competitionVector,
            BigDecimal[] interestVectorA,
            BigDecimal[] interestVectorB,
            boolean interestConsentA,
            boolean interestConsentB,
            BigDecimal novelty,
            BigDecimal historicalQuality,
            AvailabilityBucket availability,
            BigDecimal seenPenalty,
            boolean hardBoundaryExclusion,
            boolean hardSafetyExclusion,
            int eligibleActiveQuestionCount,
            UUID competitionVersionId) {
        public CompetitionScoreInput {
            Objects.requireNonNull(pairCentroid, "pairCentroid");
            Objects.requireNonNull(competitionVector, "competitionVector");
            Objects.requireNonNull(interestVectorA, "interestVectorA");
            Objects.requireNonNull(interestVectorB, "interestVectorB");
            novelty = unit(novelty, "novelty");
            historicalQuality = unit(historicalQuality, "historicalQuality");
            Objects.requireNonNull(availability, "availability");
            seenPenalty = nonNegative(seenPenalty, "seenPenalty");
            if (eligibleActiveQuestionCount < 0) {
                throw new IllegalArgumentException("eligibleActiveQuestionCount must be non-negative");
            }
            Objects.requireNonNull(competitionVersionId, "competitionVersionId");
            competitionVector = competitionVector.clone();
            interestVectorA = interestVectorA.clone();
            interestVectorB = interestVectorB.clone();
        }

        @Override
        public BigDecimal[] competitionVector() {
            return competitionVector.clone();
        }

        @Override
        public BigDecimal[] interestVectorA() {
            return interestVectorA.clone();
        }

        @Override
        public BigDecimal[] interestVectorB() {
            return interestVectorB.clone();
        }
    }

    public record CompetitionScoreResult(
            boolean eligible,
            BigDecimal competitionScore,
            AlignmentResult alignment,
            BigDecimal combinedInterestRelevance,
            BigDecimal novelty,
            BigDecimal historicalQuality,
            BigDecimal currentAvailability,
            BigDecimal seenPenalty,
            String ineligibilityReason,
            Map<String, Object> components) {
        public CompetitionScoreResult {
            Objects.requireNonNull(alignment, "alignment");
            Objects.requireNonNull(combinedInterestRelevance, "combinedInterestRelevance");
            Objects.requireNonNull(novelty, "novelty");
            Objects.requireNonNull(historicalQuality, "historicalQuality");
            Objects.requireNonNull(currentAvailability, "currentAvailability");
            Objects.requireNonNull(seenPenalty, "seenPenalty");
            components = Map.copyOf(Objects.requireNonNull(components, "components"));
            if (eligible) {
                Objects.requireNonNull(competitionScore, "competitionScore");
                ineligibilityReason = null;
            } else {
                competitionScore = null;
                Objects.requireNonNull(ineligibilityReason, "ineligibilityReason");
            }
        }

        public Optional<BigDecimal> scoreOptional() {
            return eligible ? Optional.of(competitionScore) : Optional.empty();
        }
    }

    public static CompetitionScoreResult calculate(CompetitionScoreInput input) {
        Objects.requireNonNull(input, "input");

        Map<String, Object> components = new LinkedHashMap<>();
        components.put("competitionVersionId", input.competitionVersionId().toString());
        components.put("eligibleActiveQuestionCount", input.eligibleActiveQuestionCount());

        // Hard filters first (KB: boundary/safety are hard exclusions).
        if (input.hardSafetyExclusion()) {
            return ineligible("SAFETY_EXCLUDED", AlignmentResult.unavailable(), input, components);
        }
        if (input.hardBoundaryExclusion()) {
            return ineligible("BOUNDARY_EXCLUDED", AlignmentResult.unavailable(), input, components);
        }
        if (input.eligibleActiveQuestionCount() < MIN_ELIGIBLE_QUESTIONS) {
            return ineligible("INSUFFICIENT_QUESTIONS", AlignmentResult.unavailable(), input, components);
        }

        AlignmentResult alignment = CompetitionAlignment.align(input.pairCentroid(), input.competitionVector());
        if (!alignment.available()) {
            return ineligible("ALIGNMENT_UNAVAILABLE", alignment, input, components);
        }

        // Cosine term in [-1,1] mapped to unit interval for weighted sum stability in pair formula
        // uses raw cosine as KB states cosine(...); map to [0,1] via unitInterval for score bounds.
        BigDecimal alignmentUnit = alignment.unitIntervalScore();

        BigDecimal interest = InterestSimilarity.compute(
                input.interestVectorA(), input.interestVectorB(), input.interestConsentA(), input.interestConsentB());
        // Interest relevance vs competition: average of pair interest similarity and centroid
        // interest-family cosine to competition on dims 23–30 when consented.
        BigDecimal interestToCompetition = interestToCompetition(
                input.pairCentroid().values(),
                input.competitionVector(),
                input.interestConsentA() && input.interestConsentB());
        BigDecimal combinedInterest = interest.add(interestToCompetition, MATH)
                .divide(BigDecimal.valueOf(2), MATH)
                .setScale(SCALE, ROUNDING);

        BigDecimal availability = availabilityScore(input.availability());

        // Soft boundary/safety penalties are zero here — hard path already excluded.
        BigDecimal boundaryPenalty = BigDecimal.ZERO;
        BigDecimal safetyPenalty = BigDecimal.ZERO;

        BigDecimal score = BigDecimal.ZERO;
        score = score.add(WEIGHT_ALIGNMENT.multiply(alignmentUnit, MATH), MATH);
        score = score.add(WEIGHT_INTEREST.multiply(combinedInterest, MATH), MATH);
        score = score.add(WEIGHT_NOVELTY.multiply(input.novelty(), MATH), MATH);
        score = score.add(WEIGHT_HISTORICAL.multiply(input.historicalQuality(), MATH), MATH);
        score = score.add(WEIGHT_AVAILABILITY.multiply(availability, MATH), MATH);
        score = score.subtract(input.seenPenalty(), MATH);
        score = score.subtract(boundaryPenalty, MATH);
        score = score.subtract(safetyPenalty, MATH);
        score = score.setScale(SCALE, ROUNDING);

        components.put("alignmentUnit", alignmentUnit.toPlainString());
        components.put("cosine", alignment.cosine().toPlainString());
        components.put("combinedInterestRelevance", combinedInterest.toPlainString());
        components.put("novelty", input.novelty().toPlainString());
        components.put("historicalQuality", input.historicalQuality().toPlainString());
        components.put("currentAvailability", availability.toPlainString());
        components.put("availabilityBucket", input.availability().name());
        components.put("seenPenalty", input.seenPenalty().toPlainString());
        components.put("competitionScore", score.toPlainString());
        components.put(
                "weights",
                Map.of(
                        "alignment", WEIGHT_ALIGNMENT.toPlainString(),
                        "interest", WEIGHT_INTEREST.toPlainString(),
                        "novelty", WEIGHT_NOVELTY.toPlainString(),
                        "historicalQuality", WEIGHT_HISTORICAL.toPlainString(),
                        "availability", WEIGHT_AVAILABILITY.toPlainString()));

        return new CompetitionScoreResult(
                true,
                score,
                alignment,
                combinedInterest,
                input.novelty(),
                input.historicalQuality(),
                availability,
                input.seenPenalty(),
                null,
                components);
    }

    /**
     * Bucketed availability score — never encodes individual presence (KB §12.2).
     */
    public static BigDecimal availabilityScore(AvailabilityBucket bucket) {
        Objects.requireNonNull(bucket, "bucket");
        return switch (bucket) {
            case EMPTY -> BigDecimal.ZERO.setScale(SCALE, ROUNDING);
            case LOW -> new BigDecimal("0.35").setScale(SCALE, ROUNDING);
            case MEDIUM -> new BigDecimal("0.70").setScale(SCALE, ROUNDING);
            case HIGH -> BigDecimal.ONE.setScale(SCALE, ROUNDING);
        };
    }

    private static CompetitionScoreResult ineligible(
            String reason, AlignmentResult alignment, CompetitionScoreInput input, Map<String, Object> components) {
        components.put("ineligible", reason);
        components.put("availabilityBucket", input.availability().name());
        return new CompetitionScoreResult(
                false,
                null,
                alignment,
                BigDecimal.ZERO.setScale(SCALE, ROUNDING),
                input.novelty(),
                input.historicalQuality(),
                availabilityScore(input.availability()),
                input.seenPenalty(),
                reason,
                components);
    }

    private static BigDecimal interestToCompetition(
            BigDecimal[] centroid, BigDecimal[] competition, boolean consented) {
        if (!consented) {
            return BigDecimal.ZERO.setScale(SCALE, ROUNDING);
        }
        BigDecimal[] c = new BigDecimal[32];
        BigDecimal[] k = new BigDecimal[32];
        for (int i = 0; i < 32; i++) {
            c[i] = BigDecimal.ZERO;
            k[i] = BigDecimal.ZERO;
        }
        for (int dim = InterestSimilarity.FIRST_INTEREST_DIMENSION;
                dim <= InterestSimilarity.LAST_INTEREST_DIMENSION;
                dim++) {
            int idx = dim - 1;
            c[idx] = centroid[idx];
            k[idx] = competition[idx];
        }
        // Reuse interest cosine on padded vectors with consent true.
        return InterestSimilarity.compute(c, k, true, true);
    }

    private static BigDecimal unit(BigDecimal value, String name) {
        Objects.requireNonNull(value, name);
        if (value.compareTo(BigDecimal.ZERO) < 0 || value.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException(name + " must be in [0, 1]");
        }
        return value;
    }

    private static BigDecimal nonNegative(BigDecimal value, String name) {
        Objects.requireNonNull(value, name);
        if (value.signum() < 0) {
            throw new IllegalArgumentException(name + " must be non-negative");
        }
        return value;
    }
}

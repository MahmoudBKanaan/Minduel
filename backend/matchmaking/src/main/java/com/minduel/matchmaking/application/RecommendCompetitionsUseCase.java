package com.minduel.matchmaking.application;

import com.minduel.matchmaking.application.CompetitionScoreCalculator.CompetitionScoreInput;
import com.minduel.matchmaking.application.CompetitionScoreCalculator.CompetitionScoreResult;
import com.minduel.matchmaking.application.MaximalMarginalRelevance.MmrCandidate;
import com.minduel.matchmaking.application.MaximalMarginalRelevance.MmrSelection;
import com.minduel.matchmaking.application.PairCentroidCalculator.PairCentroid;
import com.minduel.matchmaking.application.port.CompetitionRecommendationPort;
import com.minduel.matchmaking.application.port.CompetitionRecommendationPort.CompetitionOption;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Recommends up to four safe, diverse competitions after a random match accepts (KB §12.2–§12.3,
 * FR-017, BR-011).
 *
 * <p>When at least four eligible options exist, MMR returns four. Otherwise returns all safe
 * available options plus the approved neutral fallback (when needed and not already present).
 */
@Service
public class RecommendCompetitionsUseCase {
    public static final int TARGET_OPTIONS = MaximalMarginalRelevance.DEFAULT_LIMIT;

    private final CompetitionRecommendationPort competitions;

    public RecommendCompetitionsUseCase(CompetitionRecommendationPort competitions) {
        this.competitions = Objects.requireNonNull(competitions, "competitions");
    }

    public record RecommendCommand(
            UUID accountAId,
            UUID accountBId,
            String language,
            BigDecimal[] valuesA,
            BigDecimal[] valuesB,
            BigDecimal[] confidenceA,
            BigDecimal[] confidenceB,
            boolean interestConsentA,
            boolean interestConsentB) {
        public RecommendCommand {
            Objects.requireNonNull(accountAId, "accountAId");
            Objects.requireNonNull(accountBId, "accountBId");
            if (accountAId.equals(accountBId)) {
                throw new IllegalArgumentException("accounts must differ");
            }
            Objects.requireNonNull(language, "language");
            String lang = language.strip().toLowerCase(java.util.Locale.ROOT);
            if (!lang.equals("en") && !lang.equals("ar")) {
                throw new IllegalArgumentException("language must be en or ar");
            }
            language = lang;
            Objects.requireNonNull(valuesA, "valuesA");
            Objects.requireNonNull(valuesB, "valuesB");
            Objects.requireNonNull(confidenceA, "confidenceA");
            Objects.requireNonNull(confidenceB, "confidenceB");
            valuesA = valuesA.clone();
            valuesB = valuesB.clone();
            confidenceA = confidenceA.clone();
            confidenceB = confidenceB.clone();
        }

        @Override
        public BigDecimal[] valuesA() {
            return valuesA.clone();
        }

        @Override
        public BigDecimal[] valuesB() {
            return valuesB.clone();
        }

        @Override
        public BigDecimal[] confidenceA() {
            return confidenceA.clone();
        }

        @Override
        public BigDecimal[] confidenceB() {
            return confidenceB.clone();
        }
    }

    public record RecommendedCompetition(
            UUID competitionVersionId,
            BigDecimal competitionScore,
            BigDecimal relevance,
            boolean neutralFallback,
            Map<String, Object> scoreComponents) {
        public RecommendedCompetition {
            Objects.requireNonNull(competitionVersionId, "competitionVersionId");
            Objects.requireNonNull(competitionScore, "competitionScore");
            Objects.requireNonNull(relevance, "relevance");
            scoreComponents = Map.copyOf(Objects.requireNonNull(scoreComponents, "scoreComponents"));
        }
    }

    public record RecommendResult(
            List<RecommendedCompetition> options, boolean usedNeutralFallback, int eligibleCandidateCount) {
        public RecommendResult {
            options = List.copyOf(Objects.requireNonNull(options, "options"));
            if (options.size() > TARGET_OPTIONS) {
                throw new IllegalArgumentException("at most four recommendations");
            }
        }
    }

    public RecommendResult recommend(RecommendCommand command, ActorContext actor) {
        if (command == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Command and actor context are required");
        }
        if (actor.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        UUID actorId = actor.accountId().orElseThrow();
        if (!actorId.equals(command.accountAId()) && !actorId.equals(command.accountBId())) {
            throw new ObjectForbiddenException();
        }
        return recommendForPair(command);
    }

    public RecommendResult recommendForPair(RecommendCommand command) {
        Objects.requireNonNull(command, "command");

        PairCentroid centroid = PairCentroidCalculator.compute(
                command.valuesA(), command.valuesB(), command.confidenceA(), command.confidenceB());

        List<CompetitionOption> raw =
                competitions.listRecommendable(command.language(), command.accountAId(), command.accountBId());

        List<ScoredOption> eligible = new ArrayList<>();
        for (CompetitionOption option : raw) {
            if (!command.language().equalsIgnoreCase(option.language())) {
                continue;
            }
            CompetitionScoreResult score = CompetitionScoreCalculator.calculate(new CompetitionScoreInput(
                    centroid,
                    option.competitionVector(),
                    command.valuesA(),
                    command.valuesB(),
                    command.interestConsentA(),
                    command.interestConsentB(),
                    option.novelty(),
                    option.historicalQuality(),
                    option.availability(),
                    option.seenPenalty(),
                    option.hardBoundaryExclusion(),
                    option.hardSafetyExclusion(),
                    option.eligibleActiveQuestionCount(),
                    option.competitionVersionId()));
            if (!score.eligible()) {
                continue;
            }
            eligible.add(new ScoredOption(option, score));
        }

        // Higher score first for MMR seed order.
        eligible.sort((a, b) -> b.score().competitionScore().compareTo(a.score().competitionScore()));

        boolean usedFallback = false;
        List<RecommendedCompetition> options = new ArrayList<>();

        if (eligible.size() >= TARGET_OPTIONS) {
            List<MmrCandidate> mmrInput = new ArrayList<>();
            Map<Object, ScoredOption> byId = new LinkedHashMap<>();
            for (ScoredOption s : eligible) {
                MmrCandidate c = new MmrCandidate(
                        s.option().competitionVersionId(),
                        clampUnit(s.score().competitionScore()),
                        s.option().competitionVector());
                mmrInput.add(c);
                byId.put(c.id(), s);
            }
            MmrSelection selection = MaximalMarginalRelevance.select(mmrInput, TARGET_OPTIONS);
            for (MmrCandidate selected : selection.selected()) {
                ScoredOption s = byId.get(selected.id());
                options.add(toRecommended(s, false));
            }
        } else {
            for (ScoredOption s : eligible) {
                options.add(toRecommended(s, false));
            }
            if (options.size() < TARGET_OPTIONS) {
                Optional<CompetitionOption> neutral = competitions.approvedNeutralFallback(command.language());
                if (neutral.isPresent()) {
                    UUID neutralId = neutral.get().competitionVersionId();
                    boolean already = options.stream()
                            .anyMatch(o -> o.competitionVersionId().equals(neutralId));
                    if (!already) {
                        CompetitionOption n = neutral.get();
                        // Neutral fallback is trusted catalogue content; still score when possible.
                        CompetitionScoreResult score = CompetitionScoreCalculator.calculate(new CompetitionScoreInput(
                                centroid,
                                n.competitionVector(),
                                command.valuesA(),
                                command.valuesB(),
                                command.interestConsentA(),
                                command.interestConsentB(),
                                n.novelty(),
                                n.historicalQuality(),
                                n.availability(),
                                n.seenPenalty(),
                                false,
                                false,
                                Math.max(
                                        n.eligibleActiveQuestionCount(),
                                        CompetitionScoreCalculator.MIN_ELIGIBLE_QUESTIONS),
                                n.competitionVersionId()));
                        BigDecimal sc = score.eligible()
                                ? score.competitionScore()
                                : BigDecimal.ZERO.setScale(6, java.math.RoundingMode.HALF_EVEN);
                        Map<String, Object> components = new LinkedHashMap<>(
                                score.eligible() ? score.components() : Map.of("neutralFallback", true));
                        components.put("neutralFallback", true);
                        options.add(new RecommendedCompetition(neutralId, sc, clampUnit(sc), true, components));
                        usedFallback = true;
                    }
                }
            }
        }

        return new RecommendResult(options, usedFallback, eligible.size());
    }

    private static RecommendedCompetition toRecommended(ScoredOption s, boolean neutral) {
        return new RecommendedCompetition(
                s.option().competitionVersionId(),
                s.score().competitionScore(),
                clampUnit(s.score().competitionScore()),
                neutral,
                s.score().components());
    }

    private static BigDecimal clampUnit(BigDecimal score) {
        if (score.compareTo(BigDecimal.ZERO) < 0) {
            return BigDecimal.ZERO.setScale(6, java.math.RoundingMode.HALF_EVEN);
        }
        if (score.compareTo(BigDecimal.ONE) > 0) {
            return BigDecimal.ONE.setScale(6, java.math.RoundingMode.HALF_EVEN);
        }
        return score.setScale(6, java.math.RoundingMode.HALF_EVEN);
    }

    private record ScoredOption(CompetitionOption option, CompetitionScoreResult score) {}
}

package com.minduel.matchmaking.application;

import com.minduel.matchmaking.application.CompetitionAlignment.AlignmentResult;
import com.minduel.matchmaking.application.PairCentroidCalculator.PairCentroid;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Versioned question ranking formula (KB §12.4).
 *
 * <pre>
 * questionScore =
 *   0.45 × pairAffinityAlignment
 * + 0.20 × competitionFit
 * + 0.15 × novelty
 * + 0.10 × difficultyBalance
 * + 0.10 × setDiversity
 * </pre>
 */
public final class QuestionScoreCalculator {
    public static final String FORMULA_VERSION = "question-score-v1";
    public static final MathContext MATH = MathContext.DECIMAL64;
    public static final int SCALE = 6;
    public static final RoundingMode ROUNDING = RoundingMode.HALF_EVEN;

    public static final BigDecimal WEIGHT_PAIR_AFFINITY = new BigDecimal("0.45");
    public static final BigDecimal WEIGHT_COMPETITION_FIT = new BigDecimal("0.20");
    public static final BigDecimal WEIGHT_NOVELTY = new BigDecimal("0.15");
    public static final BigDecimal WEIGHT_DIFFICULTY = new BigDecimal("0.10");
    public static final BigDecimal WEIGHT_SET_DIVERSITY = new BigDecimal("0.10");

    private QuestionScoreCalculator() {}

    public record ScoreContext(
            PairCentroid pairCentroid,
            BigDecimal[] competitionVector,
            List<QuestionCandidate> alreadySelected,
            double targetMeanDifficulty) {
        public ScoreContext {
            Objects.requireNonNull(pairCentroid, "pairCentroid");
            Objects.requireNonNull(competitionVector, "competitionVector");
            if (competitionVector.length != 32) {
                throw new IllegalArgumentException("competitionVector must have length 32");
            }
            competitionVector = competitionVector.clone();
            alreadySelected = List.copyOf(Objects.requireNonNull(alreadySelected, "alreadySelected"));
            if (targetMeanDifficulty < 1.0d || targetMeanDifficulty > 5.0d) {
                throw new IllegalArgumentException("targetMeanDifficulty must be in [1, 5]");
            }
        }

        @Override
        public BigDecimal[] competitionVector() {
            return competitionVector.clone();
        }
    }

    public record QuestionScoreResult(
            BigDecimal questionScore,
            BigDecimal pairAffinityAlignment,
            BigDecimal competitionFit,
            BigDecimal novelty,
            BigDecimal difficultyBalance,
            BigDecimal setDiversity,
            String formulaVersion,
            Map<String, Object> components) {
        public QuestionScoreResult {
            Objects.requireNonNull(questionScore, "questionScore");
            Objects.requireNonNull(pairAffinityAlignment, "pairAffinityAlignment");
            Objects.requireNonNull(competitionFit, "competitionFit");
            Objects.requireNonNull(novelty, "novelty");
            Objects.requireNonNull(difficultyBalance, "difficultyBalance");
            Objects.requireNonNull(setDiversity, "setDiversity");
            Objects.requireNonNull(formulaVersion, "formulaVersion");
            components = Map.copyOf(Objects.requireNonNull(components, "components"));
        }
    }

    public static QuestionScoreResult score(QuestionCandidate candidate, ScoreContext context) {
        Objects.requireNonNull(candidate, "candidate");
        Objects.requireNonNull(context, "context");

        AlignmentResult pairAlign = CompetitionAlignment.align(context.pairCentroid(), candidate.affinityTarget());
        BigDecimal pairAffinity =
                pairAlign.available() ? pairAlign.unitIntervalScore() : BigDecimal.ZERO.setScale(SCALE, ROUNDING);

        // Competition fit: cosine between competition vector and question target (unit weights).
        BigDecimal competitionFit = cosineUnit(context.competitionVector(), candidate.affinityTarget());

        BigDecimal novelty = candidate.novelty().setScale(SCALE, ROUNDING);
        BigDecimal difficultyBalance = difficultyBalance(
                candidate.difficultyBand(), context.alreadySelected(), context.targetMeanDifficulty());
        BigDecimal setDiversity = setDiversity(candidate, context.alreadySelected());

        BigDecimal total = BigDecimal.ZERO;
        total = total.add(WEIGHT_PAIR_AFFINITY.multiply(pairAffinity, MATH), MATH);
        total = total.add(WEIGHT_COMPETITION_FIT.multiply(competitionFit, MATH), MATH);
        total = total.add(WEIGHT_NOVELTY.multiply(novelty, MATH), MATH);
        total = total.add(WEIGHT_DIFFICULTY.multiply(difficultyBalance, MATH), MATH);
        total = total.add(WEIGHT_SET_DIVERSITY.multiply(setDiversity, MATH), MATH);
        total = total.setScale(SCALE, ROUNDING);

        Map<String, Object> components = new LinkedHashMap<>();
        components.put("formulaVersion", FORMULA_VERSION);
        components.put("questionVersionId", candidate.questionVersionId().toString());
        components.put("pairAffinityAlignment", pairAffinity.toPlainString());
        components.put("competitionFit", competitionFit.toPlainString());
        components.put("novelty", novelty.toPlainString());
        components.put("difficultyBalance", difficultyBalance.toPlainString());
        components.put("setDiversity", setDiversity.toPlainString());
        components.put("questionScore", total.toPlainString());
        components.put(
                "weights",
                Map.of(
                        "pairAffinityAlignment", WEIGHT_PAIR_AFFINITY.toPlainString(),
                        "competitionFit", WEIGHT_COMPETITION_FIT.toPlainString(),
                        "novelty", WEIGHT_NOVELTY.toPlainString(),
                        "difficultyBalance", WEIGHT_DIFFICULTY.toPlainString(),
                        "setDiversity", WEIGHT_SET_DIVERSITY.toPlainString()));

        return new QuestionScoreResult(
                total,
                pairAffinity,
                competitionFit,
                novelty,
                difficultyBalance,
                setDiversity,
                FORMULA_VERSION,
                components);
    }

    /**
     * 1 when difficulty moves the running mean toward the target; lower when it pulls away.
     */
    static BigDecimal difficultyBalance(int candidateDifficulty, List<QuestionCandidate> selected, double targetMean) {
        if (selected.isEmpty()) {
            double distance = Math.abs(candidateDifficulty - targetMean) / 4.0d;
            double score = 1.0d - Math.min(1.0d, distance);
            return BigDecimal.valueOf(score).setScale(SCALE, ROUNDING);
        }
        double sum = 0;
        for (QuestionCandidate q : selected) {
            sum += q.difficultyBand();
        }
        double currentMean = sum / selected.size();
        double withCandidate = (sum + candidateDifficulty) / (selected.size() + 1);
        double before = Math.abs(currentMean - targetMean);
        double after = Math.abs(withCandidate - targetMean);
        if (after <= before) {
            return BigDecimal.ONE.setScale(SCALE, ROUNDING);
        }
        double penalty = Math.min(1.0d, (after - before) / 2.0d);
        return BigDecimal.valueOf(1.0d - penalty).setScale(SCALE, ROUNDING);
    }

    /**
     * Higher when candidate introduces tags not already heavily represented in the set.
     */
    static BigDecimal setDiversity(QuestionCandidate candidate, List<QuestionCandidate> selected) {
        if (selected.isEmpty() || candidate.topicTags().isEmpty()) {
            return BigDecimal.ONE.setScale(SCALE, ROUNDING);
        }
        Set<String> selectedTags = new HashSet<>();
        for (QuestionCandidate q : selected) {
            selectedTags.addAll(q.topicTags());
        }
        int novel = 0;
        for (String tag : candidate.topicTags()) {
            if (!selectedTags.contains(tag)) {
                novel++;
            }
        }
        double ratio = novel / (double) candidate.topicTags().size();
        return BigDecimal.valueOf(ratio).setScale(SCALE, ROUNDING);
    }

    private static BigDecimal cosineUnit(BigDecimal[] a, BigDecimal[] b) {
        double dot = 0;
        double na = 0;
        double nb = 0;
        for (int i = 0; i < 32; i++) {
            double x = a[i].doubleValue();
            double y = b[i].doubleValue();
            dot += x * y;
            na += x * x;
            nb += y * y;
        }
        if (na == 0.0d || nb == 0.0d) {
            return BigDecimal.ZERO.setScale(SCALE, ROUNDING);
        }
        double cosine = dot / (Math.sqrt(na) * Math.sqrt(nb));
        if (cosine < -1.0d) {
            cosine = -1.0d;
        } else if (cosine > 1.0d) {
            cosine = 1.0d;
        }
        return BigDecimal.valueOf((cosine + 1.0d) / 2.0d).setScale(SCALE, ROUNDING);
    }
}

package com.minduel.matchmaking.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.PairCentroidCalculator.PairCentroid;
import com.minduel.matchmaking.application.QuestionScoreCalculator.QuestionScoreResult;
import com.minduel.matchmaking.application.QuestionScoreCalculator.ScoreContext;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class QuestionScoreCalculatorTest {

    @Test
    void combinesPairAffinityCompetitionFitNoveltyDifficultyAndSetDiversity() {
        PairCentroid centroid = PairCentroidCalculator.compute(
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE));
        QuestionCandidate q = question(filled(BigDecimal.ONE), 3, List.of("alpha"), "0.8");
        QuestionScoreResult result = QuestionScoreCalculator.score(
                q, new ScoreContext(centroid, filled(BigDecimal.ONE), List.of(), 3.0d));
        assertTrue(result.questionScore().compareTo(BigDecimal.ZERO) > 0);
        assertEquals(QuestionScoreCalculator.FORMULA_VERSION, result.formulaVersion());
        assertTrue(result.components().containsKey("pairAffinityAlignment"));
        assertTrue(result.components().containsKey("competitionFit"));
        assertTrue(result.components().containsKey("novelty"));
        assertTrue(result.components().containsKey("difficultyBalance"));
        assertTrue(result.components().containsKey("setDiversity"));
    }

    @Test
    void weightsMatchKnowledgeBase() {
        assertEquals(0, QuestionScoreCalculator.WEIGHT_PAIR_AFFINITY.compareTo(new BigDecimal("0.45")));
        assertEquals(0, QuestionScoreCalculator.WEIGHT_COMPETITION_FIT.compareTo(new BigDecimal("0.20")));
        assertEquals(0, QuestionScoreCalculator.WEIGHT_NOVELTY.compareTo(new BigDecimal("0.15")));
        assertEquals(0, QuestionScoreCalculator.WEIGHT_DIFFICULTY.compareTo(new BigDecimal("0.10")));
        assertEquals(0, QuestionScoreCalculator.WEIGHT_SET_DIVERSITY.compareTo(new BigDecimal("0.10")));
    }

    @Test
    void setDiversityRewardsNewTopics() {
        QuestionCandidate prior = question(filled(BigDecimal.ONE), 3, List.of("alpha"), "0.5");
        QuestionCandidate sameTopic = question(filled(BigDecimal.ONE), 3, List.of("alpha"), "0.5");
        QuestionCandidate newTopic = question(filled(BigDecimal.ONE), 3, List.of("beta"), "0.5");
        BigDecimal dSame =
                QuestionScoreCalculator.setDiversity(sameTopic, List.of(prior));
        BigDecimal dNew = QuestionScoreCalculator.setDiversity(newTopic, List.of(prior));
        assertTrue(dNew.compareTo(dSame) > 0);
    }

    @Test
    void difficultyBalancePrefersMovingTowardTarget() {
        QuestionCandidate easy = question(filled(BigDecimal.ONE), 1, List.of("t"), "0.5");
        QuestionCandidate mid = question(filled(BigDecimal.ONE), 3, List.of("t"), "0.5");
        List<QuestionCandidate> hardSelected =
                List.of(question(filled(BigDecimal.ONE), 5, List.of("t"), "0.5"));
        BigDecimal toward =
                QuestionScoreCalculator.difficultyBalance(3, hardSelected, 3.0d);
        BigDecimal away =
                QuestionScoreCalculator.difficultyBalance(5, hardSelected, 3.0d);
        assertTrue(toward.compareTo(away) >= 0);
        assertTrue(mid.difficultyBand() == 3);
        assertTrue(easy.difficultyBand() == 1);
    }

    private static QuestionCandidate question(
            BigDecimal[] target, int difficulty, List<String> tags, String novelty) {
        return new QuestionCandidate(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "en",
                true,
                true,
                true,
                true,
                Set.of(),
                difficulty,
                tags,
                target,
                new BigDecimal(novelty));
    }

    private static BigDecimal[] filled(BigDecimal v) {
        BigDecimal[] a = new BigDecimal[32];
        Arrays.fill(a, v);
        return a;
    }
}

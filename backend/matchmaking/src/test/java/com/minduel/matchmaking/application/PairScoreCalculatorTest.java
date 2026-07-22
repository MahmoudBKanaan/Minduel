package com.minduel.matchmaking.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.NetworkSuitability.MediaViability;
import com.minduel.matchmaking.application.PairScoreCalculator.ScoreInput;
import com.minduel.matchmaking.application.PairScoreCalculator.ScoreResult;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.Arrays;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class PairScoreCalculatorTest {
    private PairScoreCalculator calculator;

    @BeforeEach
    void setUp() {
        calculator = new PairScoreCalculator();
    }

    @Test
    void persistsExactAlgorithmAndConfigVersions() {
        assertEquals("matching-v1", PairScoreCalculator.ALGORITHM_VERSION);
        assertEquals("1.0", PairScoreCalculator.CONFIG_VERSION);
        ScoreResult result = calculator.calculate(baseInput());
        assertEquals("matching-v1", result.algorithmVersion());
        assertEquals("1.0", result.configVersion());
        assertEquals("matching-v1", result.scoreComponents().get("algorithmVersion"));
        assertEquals("1.0", result.scoreComponents().get("configVersion"));
        assertEquals(
                PairScoreCalculator.CONTROL_ID, result.scoreComponents().get("controlId"));
    }

    @Test
    void combinesConfiguredComponentsIntoPairScore() {
        ScoreResult result = calculator.calculate(baseInput());
        assertTrue(result.available());
        assertNotNull(result.pairScore());
        assertTrue(result.features().affinityAvailable());
        // Identical unit vectors → affinity 1; other components non-zero.
        assertEquals(
                0,
                result.features().affinitySimilarity().orElseThrow().compareTo(bd("1.000000")));
        Map<String, Object> components = result.scoreComponents();
        assertTrue(components.containsKey("affinitySimilarity"));
        assertTrue(components.containsKey("interestSimilarity"));
        assertTrue(components.containsKey("conversationPreferenceCompatibility"));
        assertTrue(components.containsKey("waitingFairness"));
        assertTrue(components.containsKey("networkSuitability"));
        assertTrue(components.containsKey("controlledDiversity"));
        assertTrue(components.containsKey("pairScore"));
        assertTrue(components.containsKey("weights"));
        assertEquals(
                result.pairScore().toPlainString(), components.get("pairScore"));
    }

    @Test
    void unavailableWhenAffinityWeightedNormZero() {
        BigDecimal[] zeros = filled(BigDecimal.ZERO);
        ScoreInput input = new ScoreInput(
                zeros,
                zeros,
                PairScoreCalculator.unitConfidences(),
                PairScoreCalculator.unitConfidences(),
                true,
                true,
                Duration.ofSeconds(30),
                Duration.ofSeconds(40),
                "global",
                "global",
                MediaViability.HIGH,
                MediaViability.HIGH,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                null);
        ScoreResult result = calculator.calculate(input);
        assertFalse(result.available());
        assertTrue(result.pairScoreOptional().isEmpty());
        assertFalse(result.meetsSoftThreshold());
        assertFalse(result.features().affinityAvailable());
        assertFalse(result.scoreComponents().containsKey("pairScore"));
    }

    @Test
    void softThresholdUsesLongerWaitBand() {
        // Short waits require higher min score (0.62).
        ScoreResult shortWait = calculator.calculate(baseInputWithWaits(10, 20));
        assertEquals(0, shortWait.minimumPairScoreThreshold().compareTo(bd("0.62")));
        assertEquals(20L, shortWait.longerWait().getSeconds());

        ScoreResult longWait = calculator.calculate(baseInputWithWaits(10, 200));
        assertEquals(0, longWait.minimumPairScoreThreshold().compareTo(bd("0.48")));
        assertEquals(200L, longWait.longerWait().getSeconds());
    }

    @Test
    void rematchAndSafetyPenaltiesReduceScore() {
        ScoreResult clean = calculator.calculate(baseInput());
        ScoreInput penalised = new ScoreInput(
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE),
                PairScoreCalculator.unitConfidences(),
                PairScoreCalculator.unitConfidences(),
                true,
                true,
                Duration.ofSeconds(30),
                Duration.ofSeconds(30),
                "global",
                "global",
                MediaViability.HIGH,
                MediaViability.HIGH,
                bd("0.10"),
                bd("0.05"),
                null);
        ScoreResult withPenalties = calculator.calculate(penalised);
        assertTrue(clean.pairScore().compareTo(withPenalties.pairScore()) > 0);
    }

    @Test
    void scoreComponentsAreSafeForPersistenceWithoutProtectedAttributes() {
        ScoreResult result = calculator.calculate(baseInput());
        String blob = result.scoreComponents().toString().toLowerCase();
        assertFalse(blob.contains("nationality"));
        assertFalse(blob.contains("ethnicity"));
        assertFalse(blob.contains("exact_location"));
        assertFalse(blob.contains("gps"));
    }

    private ScoreInput baseInput() {
        return baseInputWithWaits(30, 45);
    }

    private ScoreInput baseInputWithWaits(long waitASeconds, long waitBSeconds) {
        return new ScoreInput(
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE),
                PairScoreCalculator.unitConfidences(),
                PairScoreCalculator.unitConfidences(),
                true,
                true,
                Duration.ofSeconds(waitASeconds),
                Duration.ofSeconds(waitBSeconds),
                "global",
                "global",
                MediaViability.HIGH,
                MediaViability.HIGH,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                null);
    }

    private static BigDecimal[] filled(BigDecimal value) {
        BigDecimal[] arr = new BigDecimal[32];
        Arrays.fill(arr, value);
        return arr;
    }

    private static BigDecimal bd(String v) {
        return new BigDecimal(v).setScale(6, RoundingMode.HALF_EVEN);
    }
}

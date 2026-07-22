package com.minduel.progression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.minduel.progression.application.ExperienceCalculator;
import com.minduel.progression.application.ExperienceCalculator.OutcomeClass;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Ticket 1348: exhaustive winner experience formula coverage — adjusted scores 0..100 and exact
 * {@code × 0.01} increments (KB FR-035 / BR-031).
 */
@DisplayName("1348 ExperienceCalculator adjusted score × 0.01")
final class ExperienceCalculatorTest {
    private final ExperienceCalculator calculator = new ExperienceCalculator();

    @ParameterizedTest(name = "adjusted {0} → gain {0}×0.01")
    @MethodSource("allAdjustedScores")
    void winnerGainIsExactOneHundredthOfAdjustedScore(int adjusted) {
        BigDecimal expected = BigDecimal.valueOf(adjusted)
                .multiply(new BigDecimal("0.01"))
                .setScale(2, RoundingMode.UNNECESSARY);
        BigDecimal actual = calculator.calculate(OutcomeClass.WINNER, adjusted);
        assertEquals(0, expected.compareTo(actual), () -> "expected " + expected + " got " + actual);
        assertEquals(2, actual.scale());
        assertEquals(expected, actual);
    }

    static Stream<Integer> allAdjustedScores() {
        return IntStream.rangeClosed(0, 100).boxed();
    }

    @Test
    void successiveIncrementsAreExactlyOneCent() {
        BigDecimal previous = calculator.calculate(OutcomeClass.WINNER, 0);
        assertEquals(new BigDecimal("0.00"), previous);
        for (int score = 1; score <= 100; score++) {
            BigDecimal current = calculator.calculate(OutcomeClass.WINNER, score);
            BigDecimal step = current.subtract(previous);
            assertEquals(
                    new BigDecimal("0.01"),
                    step,
                    () -> "step from previous to " + current + " must be 0.01");
            previous = current;
        }
        assertEquals(new BigDecimal("1.00"), previous);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 10, 25, 50, 75, 99, 100})
    void sampleWinnerGainsMatchReferenceTable(int adjusted) {
        BigDecimal expected = BigDecimal.valueOf(adjusted)
                .multiply(ExperienceCalculator.GAIN_FACTOR)
                .setScale(2, RoundingMode.UNNECESSARY);
        assertEquals(expected, calculator.calculate(OutcomeClass.WINNER, adjusted));
    }

    @Test
    void rejectsOutOfRangeAdjustedScoresForWinner() {
        assertThrows(IllegalArgumentException.class, () -> calculator.calculate(OutcomeClass.WINNER, -1));
        assertThrows(IllegalArgumentException.class, () -> calculator.calculate(OutcomeClass.WINNER, 101));
    }
}

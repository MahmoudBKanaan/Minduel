package com.minduel.progression.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.minduel.progression.application.ExperienceCalculator.OutcomeClass;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

@DisplayName("1321 ExperienceCalculator")
final class ExperienceCalculatorTest {
    private final ExperienceCalculator calculator = new ExperienceCalculator();

    @ParameterizedTest
    @CsvSource({
        "0,0.00",
        "1,0.01",
        "10,0.10",
        "50,0.50",
        "80,0.80",
        "90,0.90",
        "100,1.00"
    })
    void winnerGainIsAdjustedScoreTimesPointZeroOne(int adjusted, String expected) {
        assertEquals(new BigDecimal(expected), calculator.calculate(OutcomeClass.WINNER, adjusted));
    }

    @ParameterizedTest
    @EnumSource(
            value = OutcomeClass.class,
            names = {"LOSER", "TIE", "CANCELLATION", "FORFEIT", "DOUBLE_DISQUALIFICATION"})
    void nonWinnerOutcomesReceiveZero(OutcomeClass outcome) {
        assertEquals(ExperienceCalculator.ZERO, calculator.calculate(outcome, 100));
        assertEquals(ExperienceCalculator.ZERO, calculator.calculate(outcome, 0));
    }

    @Test
    void calculateForResultCoversFlags() {
        assertEquals(
                new BigDecimal("0.75"),
                calculator.calculateForResult(true, false, false, false, false, 75));
        assertEquals(
                ExperienceCalculator.ZERO,
                calculator.calculateForResult(false, false, false, false, false, 75));
        assertEquals(
                ExperienceCalculator.ZERO,
                calculator.calculateForResult(true, true, false, false, false, 75));
        assertEquals(
                ExperienceCalculator.ZERO,
                calculator.calculateForResult(false, false, true, false, false, 75));
        assertEquals(
                ExperienceCalculator.ZERO,
                calculator.calculateForResult(true, false, false, true, false, 75));
        assertEquals(
                ExperienceCalculator.ZERO,
                calculator.calculateForResult(true, false, false, false, true, 75));
    }

    @Test
    void rejectsAdjustedScoreOutOfRangeForWinner() {
        assertThrows(IllegalArgumentException.class, () -> calculator.calculate(OutcomeClass.WINNER, -1));
        assertThrows(IllegalArgumentException.class, () -> calculator.calculate(OutcomeClass.WINNER, 101));
    }
}

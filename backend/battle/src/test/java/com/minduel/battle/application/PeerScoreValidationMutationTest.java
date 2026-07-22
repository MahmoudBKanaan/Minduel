package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Ticket 1318 (score validation focus): exhaustive boundary coverage for {@link PeerScoreValidation}
 * so boundary mutants (off-by-one, removed conditionals) are killed.
 */
@DisplayName("1318 PeerScoreValidation mutation coverage")
final class PeerScoreValidationMutationTest {

    @ParameterizedTest(name = "integer {0} → {1}")
    @MethodSource("integerCases")
    void integerValidation(int score, String expected) {
        assertEquals(expected, PeerScoreValidation.validateIntegerScore(score));
    }

    static Stream<Arguments> integerCases() {
        return Stream.of(
                Arguments.of(0, PeerScoreValidation.SCORE_ACCEPTED),
                Arguments.of(10, PeerScoreValidation.SCORE_ACCEPTED),
                Arguments.of(5, PeerScoreValidation.SCORE_ACCEPTED),
                Arguments.of(-1, PeerScoreValidation.SCORE_OUT_OF_RANGE),
                Arguments.of(11, PeerScoreValidation.SCORE_OUT_OF_RANGE),
                Arguments.of(Integer.MIN_VALUE, PeerScoreValidation.SCORE_OUT_OF_RANGE),
                Arguments.of(Integer.MAX_VALUE, PeerScoreValidation.SCORE_OUT_OF_RANGE));
    }

    @ParameterizedTest(name = "token [{0}] → {1}")
    @MethodSource("tokenCases")
    void jsonTokenValidation(String token, String expected) {
        assertEquals(expected, PeerScoreValidation.validateJsonNumberToken(token));
    }

    static Stream<Arguments> tokenCases() {
        return Stream.of(
                Arguments.of("0", PeerScoreValidation.SCORE_ACCEPTED),
                Arguments.of("10", PeerScoreValidation.SCORE_ACCEPTED),
                Arguments.of(" 3 ", PeerScoreValidation.SCORE_ACCEPTED),
                Arguments.of("-1", PeerScoreValidation.SCORE_OUT_OF_RANGE),
                Arguments.of("11", PeerScoreValidation.SCORE_OUT_OF_RANGE),
                Arguments.of("8.0", PeerScoreValidation.SCORE_NOT_INTEGER),
                Arguments.of("8.5", PeerScoreValidation.SCORE_NOT_INTEGER),
                Arguments.of("1e1", PeerScoreValidation.SCORE_NOT_INTEGER),
                Arguments.of("1E1", PeerScoreValidation.SCORE_NOT_INTEGER),
                Arguments.of("++1", PeerScoreValidation.SCORE_NOT_INTEGER),
                Arguments.of("x", PeerScoreValidation.SCORE_NOT_INTEGER),
                Arguments.of(null, PeerScoreValidation.SCORE_NOT_INTEGER),
                Arguments.of("", PeerScoreValidation.SCORE_NOT_INTEGER),
                Arguments.of("   ", PeerScoreValidation.SCORE_NOT_INTEGER));
    }

    @Test
    void acceptedDiffersFromOutOfRangeAndNotInteger() {
        assertNotEquals(
                PeerScoreValidation.SCORE_ACCEPTED, PeerScoreValidation.SCORE_OUT_OF_RANGE);
        assertNotEquals(
                PeerScoreValidation.SCORE_ACCEPTED, PeerScoreValidation.SCORE_NOT_INTEGER);
        assertNotEquals(
                PeerScoreValidation.SCORE_OUT_OF_RANGE, PeerScoreValidation.SCORE_NOT_INTEGER);
    }
}

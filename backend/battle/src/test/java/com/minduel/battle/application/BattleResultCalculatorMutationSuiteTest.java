package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.BattleResultCalculator.CalculationInput;
import com.minduel.battle.application.BattleResultCalculator.CalculationResult;
import com.minduel.battle.application.BattleResultCalculator.SeatTotals;
import com.minduel.battle.domain.BattleResult;
import com.minduel.battle.domain.FairnessResponse;
import com.minduel.battle.domain.Strike;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Ticket 1318: mutation-oriented branch suite for {@link BattleResultCalculator}, {@link
 * PeerScoreValidation} and fairness strike generation. Targets ≥95% branch coverage on these units
 * and is intended to kill ≥75% of PITest mutants (see battle {@code pom.xml} mutationThreshold).
 */
@DisplayName("1318 mutation suite for scoring / fairness")
final class BattleResultCalculatorMutationSuiteTest {
    private static final Instant T0 = Instant.parse("2026-07-23T15:00:00Z");
    private static final UUID ACCOUNT_A = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID ACCOUNT_B = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");

    private final BattleResultCalculator calculator = new BattleResultCalculator();

    @Nested
    @DisplayName("BattleResultCalculator")
    class CalculatorBranches {
        @ParameterizedTest
        @CsvSource({
            "0,0,false",
            "2,0,false",
            "3,10,false",
            "4,10,false",
            "5,10,true",
            "10,10,true"
        })
        void totalsPenaltyAndAutoLossThresholds(
                int strikes, int expectedPenalty, boolean expectedAuto) {
            SeatTotals totals = BattleResultCalculator.totals(40, strikes);
            assertEquals(expectedPenalty, totals.penalty());
            assertEquals(Math.max(0, 40 - expectedPenalty), totals.adjustedScore());
            assertEquals(expectedAuto, totals.automaticLoss());
            assertEquals(40, totals.rawScore());
            assertEquals(strikes, totals.strikes());
        }

        @Test
        void totalsClampAdjustedAtZeroWhenRawBelowPenalty() {
            SeatTotals clamped = BattleResultCalculator.totals(5, 3);
            assertEquals(10, clamped.penalty());
            assertEquals(0, clamped.adjustedScore());
            assertFalse(clamped.automaticLoss());
        }

        @Test
        void totalsRejectInvalidRawStrikesPenaltyConsistency() {
            assertThrows(IllegalArgumentException.class, () -> BattleResultCalculator.totals(-1, 0));
            assertThrows(IllegalArgumentException.class, () -> BattleResultCalculator.totals(101, 0));
            assertThrows(IllegalArgumentException.class, () -> BattleResultCalculator.totals(10, -1));
            assertThrows(IllegalArgumentException.class, () -> BattleResultCalculator.totals(10, 11));
            assertThrows(
                    IllegalArgumentException.class,
                    () -> new SeatTotals(10, 0, 5, 5, false));
            assertThrows(
                    IllegalArgumentException.class,
                    () -> new SeatTotals(10, 0, 0, 9, false));
            assertThrows(
                    IllegalArgumentException.class,
                    () -> new SeatTotals(10, 5, 10, 0, false));
        }

        @Test
        void sumRequiresExactlyTenInRangeScores() {
            assertEquals(0, BattleResultCalculator.sum(ten(0)));
            assertEquals(100, BattleResultCalculator.sum(ten(10)));
            assertEquals(55, BattleResultCalculator.sum(List.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)));
            assertThrows(IllegalArgumentException.class, () -> BattleResultCalculator.sum(List.of()));
            assertThrows(IllegalArgumentException.class, () -> BattleResultCalculator.sum(List.of(1)));
            assertThrows(NullPointerException.class, () -> BattleResultCalculator.sum(null));
            List<Integer> badLow = ten(0);
            badLow = new ArrayList<>(badLow);
            badLow.set(0, -1);
            List<Integer> finalBadLow = badLow;
            assertThrows(IllegalArgumentException.class, () -> BattleResultCalculator.sum(finalBadLow));
            List<Integer> badHigh = new ArrayList<>(ten(0));
            badHigh.set(3, 11);
            assertThrows(IllegalArgumentException.class, () -> BattleResultCalculator.sum(badHigh));
        }

        @ParameterizedTest
        @MethodSource("outcomePriorityCases")
        void resolveOutcomePriorityCoversAllBranches(
                boolean aAuto, boolean bAuto, int adjA, int adjB, BattleResult.Outcome expected) {
            assertEquals(
                    expected,
                    BattleResultCalculator.resolveOutcomePriority(aAuto, bAuto, adjA, adjB));
        }

        static Stream<Arguments> outcomePriorityCases() {
            return Stream.of(
                    Arguments.of(true, true, 0, 0, BattleResult.Outcome.DOUBLE_DISQUALIFICATION),
                    Arguments.of(true, true, 99, 1, BattleResult.Outcome.DOUBLE_DISQUALIFICATION),
                    Arguments.of(true, false, 99, 0, BattleResult.Outcome.ACCOUNT_B_WIN),
                    Arguments.of(false, true, 0, 99, BattleResult.Outcome.ACCOUNT_A_WIN),
                    Arguments.of(false, false, 70, 60, BattleResult.Outcome.ACCOUNT_A_WIN),
                    Arguments.of(false, false, 60, 70, BattleResult.Outcome.ACCOUNT_B_WIN),
                    Arguments.of(false, false, 50, 50, BattleResult.Outcome.DRAW),
                    Arguments.of(false, false, 0, 0, BattleResult.Outcome.DRAW));
        }

        @Test
        void calculateRejectsInvalidInputsAndAppliesFullPipeline() {
            assertThrows(NullPointerException.class, () -> calculator.calculate(null));
            assertThrows(
                    IllegalArgumentException.class,
                    () -> new CalculationInput(
                            UUID.randomUUID(),
                            ACCOUNT_A,
                            ACCOUNT_B,
                            List.of(1),
                            ten(5),
                            0,
                            0,
                            T0,
                            "scoring-v1"));

            List<Integer> badA = new ArrayList<>(ten(5));
            badA.set(0, 11);
            assertThrows(
                    IllegalArgumentException.class,
                    () -> new CalculationInput(
                            UUID.randomUUID(),
                            ACCOUNT_A,
                            ACCOUNT_B,
                            badA,
                            ten(5),
                            0,
                            0,
                            T0,
                            "scoring-v1"));

            List<Integer> badB = new ArrayList<>(ten(5));
            badB.set(9, -1);
            assertThrows(
                    IllegalArgumentException.class,
                    () -> new CalculationInput(
                            UUID.randomUUID(),
                            ACCOUNT_A,
                            ACCOUNT_B,
                            ten(5),
                            badB,
                            0,
                            0,
                            T0,
                            "scoring-v1"));

            CalculationResult draw = calculator.calculate(input(ten(8), ten(8), 0, 0));
            assertEquals(BattleResult.Outcome.DRAW, draw.outcome());
            assertNull(draw.winnerAccountId());

            CalculationResult aWins = calculator.calculate(input(ten(9), ten(8), 0, 0));
            assertEquals(BattleResult.Outcome.ACCOUNT_A_WIN, aWins.outcome());
            assertEquals(ACCOUNT_A, aWins.winnerAccountId());

            CalculationResult bWins = calculator.calculate(input(ten(7), ten(9), 0, 0));
            assertEquals(BattleResult.Outcome.ACCOUNT_B_WIN, bWins.outcome());
            assertEquals(ACCOUNT_B, bWins.winnerAccountId());

            CalculationResult penaltyDraw = calculator.calculate(input(ten(9), ten(8), 3, 0));
            assertEquals(10, penaltyDraw.seatA().penalty());
            assertEquals(80, penaltyDraw.seatA().adjustedScore());
            assertEquals(80, penaltyDraw.seatB().adjustedScore());
            assertEquals(BattleResult.Outcome.DRAW, penaltyDraw.outcome());

            CalculationResult autoA = calculator.calculate(input(ten(10), ten(1), 5, 0));
            assertTrue(autoA.seatA().automaticLoss());
            assertEquals(BattleResult.Outcome.ACCOUNT_B_WIN, autoA.outcome());
            assertEquals(ACCOUNT_B, autoA.winnerAccountId());

            CalculationResult autoB = calculator.calculate(input(ten(1), ten(10), 0, 5));
            assertTrue(autoB.seatB().automaticLoss());
            assertEquals(BattleResult.Outcome.ACCOUNT_A_WIN, autoB.outcome());

            CalculationResult doubleDq = calculator.calculate(input(ten(10), ten(10), 5, 5));
            assertEquals(BattleResult.Outcome.DOUBLE_DISQUALIFICATION, doubleDq.outcome());
            assertNull(doubleDq.winnerAccountId());
            assertTrue(doubleDq.seatA().automaticLoss());
            assertTrue(doubleDq.seatB().automaticLoss());
        }

        private CalculationInput input(
                List<Integer> scoresA, List<Integer> scoresB, int strikesA, int strikesB) {
            return new CalculationInput(
                    UUID.randomUUID(),
                    ACCOUNT_A,
                    ACCOUNT_B,
                    scoresA,
                    scoresB,
                    strikesA,
                    strikesB,
                    T0,
                    "scoring-v1");
        }
    }

    @Nested
    @DisplayName("PeerScoreValidation")
    class ScoreValidationBranches {
        @ParameterizedTest
        @ValueSource(ints = {0, 1, 5, 9, 10})
        void acceptsIntegerScoresInRange(int score) {
            assertEquals(PeerScoreValidation.SCORE_ACCEPTED, PeerScoreValidation.validateIntegerScore(score));
        }

        @ParameterizedTest
        @ValueSource(ints = {-1, -100, 11, 100})
        void rejectsIntegerScoresOutOfRange(int score) {
            assertEquals(
                    PeerScoreValidation.SCORE_OUT_OF_RANGE, PeerScoreValidation.validateIntegerScore(score));
        }

        @ParameterizedTest
        @CsvSource({
            "0,SCORE_ACCEPTED",
            "10,SCORE_ACCEPTED",
            "7,SCORE_ACCEPTED",
            "-1,SCORE_OUT_OF_RANGE",
            "11,SCORE_OUT_OF_RANGE",
            "8.5,SCORE_NOT_INTEGER",
            "1e2,SCORE_NOT_INTEGER",
            "1E2,SCORE_NOT_INTEGER",
            "abc,SCORE_NOT_INTEGER"
        })
        void validateJsonNumberTokenCoversBranches(String token, String expected) {
            assertEquals(expected, PeerScoreValidation.validateJsonNumberToken(token));
        }

        @Test
        void validateJsonNumberTokenNullBlankAndWhitespaceInteger() {
            assertEquals(
                    PeerScoreValidation.SCORE_NOT_INTEGER, PeerScoreValidation.validateJsonNumberToken(null));
            assertEquals(
                    PeerScoreValidation.SCORE_NOT_INTEGER, PeerScoreValidation.validateJsonNumberToken(""));
            assertEquals(
                    PeerScoreValidation.SCORE_NOT_INTEGER, PeerScoreValidation.validateJsonNumberToken("   "));
            assertEquals(
                    PeerScoreValidation.SCORE_ACCEPTED, PeerScoreValidation.validateJsonNumberToken("  9  "));
        }
    }

    @Nested
    @DisplayName("Fairness strike generation")
    class FairnessStrikeBranches {
        @Test
        void unfairGeneratesStrikeFairAndTimeoutDoNot() {
            UUID recipient = UUID.randomUUID();
            UUID scorer = UUID.randomUUID();
            Instant at = T0;

            FairnessResponse unfair = FairnessResponse.submit(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    recipient,
                    FairnessResponse.Verdict.UNFAIR,
                    UUID.randomUUID(),
                    at);
            assertTrue(unfair.generatesStrike());
            assertTrue(unfair.isUnfair());
            Strike strike = Strike.fromUnfairResponse(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    unfair.peerScoreId(),
                    unfair,
                    scorer,
                    at);
            assertEquals(scorer, strike.againstScorer());
            assertEquals(recipient, strike.assignedBy());
            assertTrue(strike.concealedDuringLiveBattle());
            assertFalse(strike.isActiveBattleProjection());

            FairnessResponse fair = FairnessResponse.submit(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    recipient,
                    FairnessResponse.Verdict.FAIR,
                    UUID.randomUUID(),
                    at);
            assertFalse(fair.generatesStrike());
            assertThrows(
                    IllegalArgumentException.class,
                    () -> Strike.fromUnfairResponse(
                            UUID.randomUUID(),
                            UUID.randomUUID(),
                            UUID.randomUUID(),
                            fair.peerScoreId(),
                            fair,
                            scorer,
                            at));

            FairnessResponse timeout = FairnessResponse.noResponse(
                    UUID.randomUUID(), UUID.randomUUID(), recipient, UUID.randomUUID(), at);
            assertFalse(timeout.generatesStrike());
            assertTrue(timeout.isNoResponse());
            assertThrows(
                    IllegalArgumentException.class,
                    () -> Strike.fromUnfairResponse(
                            UUID.randomUUID(),
                            UUID.randomUUID(),
                            UUID.randomUUID(),
                            timeout.peerScoreId(),
                            timeout,
                            scorer,
                            at));
        }

        @Test
        void strikeRejectsSelfTargetAndMissingUnfair() {
            UUID same = UUID.randomUUID();
            FairnessResponse unfair = FairnessResponse.submit(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    same,
                    FairnessResponse.Verdict.UNFAIR,
                    UUID.randomUUID(),
                    T0);
            assertThrows(
                    IllegalArgumentException.class,
                    () -> new Strike(
                            UUID.randomUUID(),
                            UUID.randomUUID(),
                            UUID.randomUUID(),
                            unfair.peerScoreId(),
                            unfair.id(),
                            same,
                            same,
                            T0));
            assertThrows(
                    NullPointerException.class,
                    () -> Strike.fromUnfairResponse(
                            UUID.randomUUID(),
                            UUID.randomUUID(),
                            UUID.randomUUID(),
                            UUID.randomUUID(),
                            null,
                            UUID.randomUUID(),
                            T0));
        }

        @ParameterizedTest
        @CsvSource({
            "0,false,false,0",
            "2,false,false,0",
            "3,true,false,10",
            "4,true,false,10",
            "5,true,true,10",
            "10,true,true,10"
        })
        void strikeThresholdHelpers(int count, boolean penalty, boolean autoLoss, int points) {
            assertEquals(penalty, Strike.appliesPenalty(count));
            assertEquals(autoLoss, Strike.causesAutomaticLoss(count));
            assertEquals(points, Strike.penaltyPointsFor(count));
        }

        @Test
        void fairnessResponseRejectsStrikeFlagWithoutUnfair() {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> new FairnessResponse(
                            UUID.randomUUID(),
                            UUID.randomUUID(),
                            UUID.randomUUID(),
                            "FAIR",
                            UUID.randomUUID(),
                            T0,
                            true));
            assertThrows(
                    IllegalArgumentException.class,
                    () -> new FairnessResponse(
                            UUID.randomUUID(),
                            UUID.randomUUID(),
                            UUID.randomUUID(),
                            "UNKNOWN",
                            UUID.randomUUID(),
                            T0,
                            false));
        }
    }

    private static List<Integer> ten(int score) {
        List<Integer> list = new ArrayList<>(10);
        for (int i = 0; i < 10; i++) {
            list.add(score);
        }
        return list;
    }
}

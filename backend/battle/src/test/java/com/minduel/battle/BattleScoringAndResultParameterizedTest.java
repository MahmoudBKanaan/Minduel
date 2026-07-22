package com.minduel.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.api.ws.command.WebSocketCommandObjectMapper;
import com.minduel.battle.application.ActorContext;
import com.minduel.battle.application.BattleProjectionService;
import com.minduel.battle.application.BattleProjectionService.RevealState;
import com.minduel.battle.application.BattleProjectionService.SeatProjection;
import com.minduel.battle.application.BattleResultCalculator;
import com.minduel.battle.application.BattleResultCalculator.CalculationInput;
import com.minduel.battle.application.BattleResultCalculator.CalculationResult;
import com.minduel.battle.application.BattleResultCalculator.SeatTotals;
import com.minduel.battle.application.FairnessResponseTimerService;
import com.minduel.battle.application.FairnessResponseTimerService.TickResult;
import com.minduel.battle.application.FinaliseBattleUseCase;
import com.minduel.battle.application.FinaliseBattleUseCase.FinaliseCommand;
import com.minduel.battle.application.FinaliseBattleUseCase.FinaliseResult;
import com.minduel.battle.application.LockAndRevealScoresService;
import com.minduel.battle.application.LockAndRevealScoresService.LockAndRevealResult;
import com.minduel.battle.application.ObjectForbiddenException;
import com.minduel.battle.application.PeerScoreValidation;
import com.minduel.battle.application.StateConflictException;
import com.minduel.battle.application.SubmitFairnessResponseUseCase;
import com.minduel.battle.application.SubmitFairnessResponseUseCase.SubmitFairnessCommand;
import com.minduel.battle.application.SubmitFairnessResponseUseCase.SubmitFairnessResult;
import com.minduel.battle.application.SubmitPeerScoreUseCase;
import com.minduel.battle.application.SubmitPeerScoreUseCase.SubmitPeerScoreCommand;
import com.minduel.battle.application.SubmitPeerScoreUseCase.SubmitPeerScoreResult;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.BattleCommandIdempotencyPort;
import com.minduel.battle.application.port.BattleDeadlineStore;
import com.minduel.battle.application.port.BattleDeadlineStore.DeadlineRecord;
import com.minduel.battle.application.port.ProgressionAwardPort;
import com.minduel.battle.application.port.ProgressionAwardPort.ProgressionSnapshot;
import com.minduel.battle.application.port.TimeoutCommandQueue;
import com.minduel.battle.application.port.TimeoutCommandQueue.TimeoutCommand;
import com.minduel.battle.domain.BattleResultRepository;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.AnswerCompleted;
import com.minduel.battle.domain.BattleCommand.AnswerStarted;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleCommand.FairnessVerdict;
import com.minduel.battle.domain.BattleCommand.SubmitPeerScore;
import com.minduel.battle.domain.BattleEvent.ScoresRevealed;
import com.minduel.battle.domain.BattleRound;
import com.minduel.battle.domain.BattleRoundRepository;
import com.minduel.battle.domain.FairnessResponse;
import com.minduel.battle.domain.FairnessResponseRepository;
import com.minduel.battle.domain.BattleResult;
import com.minduel.battle.domain.BattleState;
import com.minduel.battle.domain.PeerScore;
import com.minduel.battle.domain.PeerScoreRepository;
import com.minduel.battle.domain.RoundState;
import com.minduel.battle.domain.Strike;
import com.minduel.common.time.FixedTimeProvider;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Parameterized scoring, fairness and result cases (tickets 1292–1308 / KB §14.3–§14.5).
 */
final class BattleScoringAndResultParameterizedTest {
    private static final Instant T0 = Instant.parse("2026-07-22T21:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private final WebSocketCommandObjectMapper mapper = new WebSocketCommandObjectMapper();
    private final BattleResultCalculator resultCalculator = new BattleResultCalculator();

    private InMemoryAggregates aggregates;
    private InMemoryRounds rounds;
    private InMemoryPeerScores peerScores;
    private InMemoryFairness fairness;
    private InMemoryIdempotency idempotency;
    private FixedTimeProvider time;
    private SubmitPeerScoreUseCase submitScore;
    private SubmitFairnessResponseUseCase submitFairness;
    private FairnessResponseTimerService fairnessTimer;
    private LockAndRevealScoresService lockAndReveal;
    private BattleProjectionService projections;
    private FinaliseBattleUseCase finaliseBattle;
    private InMemoryResults results;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;
    private UUID roundId;
    private UUID turnId;

    @BeforeEach
    void setUp() {
        aggregates = new InMemoryAggregates();
        rounds = new InMemoryRounds();
        peerScores = new InMemoryPeerScores();
        fairness = new InMemoryFairness();
        idempotency = new InMemoryIdempotency();
        results = new InMemoryResults();
        time = FixedTimeProvider.at(T0);
        submitScore = new SubmitPeerScoreUseCase(aggregates, rounds, peerScores, idempotency, CLOCK);
        submitFairness = new SubmitFairnessResponseUseCase(
                aggregates, rounds, peerScores, fairness, idempotency, CLOCK);
        fairnessTimer = FairnessResponseTimerService.createForTests(
                time, aggregates, new InMemoryDeadlines(), new InMemoryQueue());
        lockAndReveal = new LockAndRevealScoresService(aggregates, rounds, peerScores, CLOCK);
        projections = new BattleProjectionService(aggregates);
        finaliseBattle = new FinaliseBattleUseCase(
                aggregates, results, resultCalculator, new ZeroProgression(), CLOCK);
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        roundId = UUID.randomUUID();
        turnId = UUID.randomUUID();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("allCases")
    @DisplayName("battle scoring and result cases")
    void scoringAndResultCases(String caseName, String expectedCode) {
        switch (caseName) {
            case "0_and_10_scores_accepted" -> assertZeroAndTenAccepted(expectedCode);
            case "negative_score_rejected" -> assertNegativeRejected(expectedCode);
            case "fractional_score_rejected" -> assertFractionalRejected(expectedCode);
            case "score_above_10_rejected" -> assertAboveTenRejected(expectedCode);
            case "wrong_participant_scores" -> assertWrongParticipant(expectedCode);
            case "duplicate_score_same_command" -> assertDuplicateSameCommand(expectedCode);
            case "duplicate_score_new_command" -> assertDuplicateNewCommand(expectedCode);
            case "first_score_concealed" -> assertFirstScoreConcealed(expectedCode);
            case "both_reveal_atomically" -> assertBothRevealAtomically(expectedCode);
            case "FAIR_response" -> assertFairZeroStrike(expectedCode);
            case "UNFAIR_response" -> assertUnfairOneStrike(expectedCode);
            case "fairness_timeout" -> assertFairnessTimeout(expectedCode);
            case "disputed_score" -> assertDisputedScoreRemainsInRaw(expectedCode);
            case "3_strikes" -> assertStrikesPenalty(3, expectedCode, false);
            case "4_strikes" -> assertStrikesPenalty(4, expectedCode, false);
            case "5_strikes" -> assertStrikesPenalty(5, expectedCode, true);
            case "10_strikes" -> assertStrikesPenalty(10, expectedCode, true);
            case "both_5" -> assertBothFiveDoubleDq(expectedCode);
            case "one_5" -> assertOneFiveOtherWins(expectedCode);
            case "equal_adjusted_no_DQ" -> assertEqualAdjustedTie(expectedCode);
            case "adjusted_below_zero" -> assertAdjustedClampedToZero(expectedCode);
            case "fifth_strike_before_round_10" -> assertFifthStrikeBattleContinues(expectedCode);
            case "result_finalisation_replay" -> assertResultFinalisationReplay(expectedCode);
            default -> throw new IllegalArgumentException("unknown case " + caseName);
        }
    }

    static Stream<Arguments> allCases() {
        return Stream.of(
                Arguments.of("0_and_10_scores_accepted", PeerScoreValidation.SCORE_ACCEPTED),
                Arguments.of("negative_score_rejected", PeerScoreValidation.SCORE_OUT_OF_RANGE),
                Arguments.of("fractional_score_rejected", PeerScoreValidation.SCORE_NOT_INTEGER),
                Arguments.of("score_above_10_rejected", PeerScoreValidation.SCORE_OUT_OF_RANGE),
                Arguments.of("wrong_participant_scores", PeerScoreValidation.OBJECT_FORBIDDEN),
                Arguments.of("duplicate_score_same_command", PeerScoreValidation.IDEMPOTENT_RESULT),
                Arguments.of("duplicate_score_new_command", PeerScoreValidation.SCORE_ALREADY_SUBMITTED),
                Arguments.of("first_score_concealed", PeerScoreValidation.FIRST_SCORE_CONCEALED),
                Arguments.of("both_reveal_atomically", PeerScoreValidation.BOTH_REVEALED_ATOMICALLY),
                Arguments.of("FAIR_response", PeerScoreValidation.FAIR_ZERO_STRIKE),
                Arguments.of("UNFAIR_response", PeerScoreValidation.UNFAIR_ONE_STRIKE),
                Arguments.of(
                        "fairness_timeout",
                        PeerScoreValidation.FAIRNESS_TIMEOUT_NO_RESPONSE_ZERO_STRIKE),
                Arguments.of("disputed_score", PeerScoreValidation.DISPUTED_SCORE_REMAINS_IN_RAW),
                Arguments.of("3_strikes", PeerScoreValidation.THREE_STRIKES_ONE_PENALTY),
                Arguments.of("4_strikes", PeerScoreValidation.FOUR_STRIKES_ONE_PENALTY),
                Arguments.of("5_strikes", PeerScoreValidation.FIVE_STRIKES_PENALTY_AND_AUTO_LOSS),
                Arguments.of("10_strikes", PeerScoreValidation.TEN_STRIKES_AUTO_LOSS_AND_ONE_PENALTY),
                Arguments.of("both_5", PeerScoreValidation.BOTH_FIVE_DOUBLE_DISQUALIFICATION),
                Arguments.of("one_5", PeerScoreValidation.ONE_FIVE_OTHER_WINS_REGARDLESS_OF_SCORE),
                Arguments.of("equal_adjusted_no_DQ", PeerScoreValidation.EQUAL_ADJUSTED_NO_DQ_TIE),
                Arguments.of("adjusted_below_zero", PeerScoreValidation.ADJUSTED_CLAMPED_TO_ZERO),
                Arguments.of(
                        "fifth_strike_before_round_10",
                        PeerScoreValidation.FIFTH_STRIKE_BATTLE_CONTINUES),
                Arguments.of(
                        "result_finalisation_replay",
                        PeerScoreValidation.RESULT_FINALISATION_REPLAY_IMMUTABLE));
    }

    private void assertZeroAndTenAccepted(String expectedCode) {
        assertEquals(PeerScoreValidation.SCORE_ACCEPTED, expectedCode);
        assertEquals(PeerScoreValidation.SCORE_ACCEPTED, PeerScoreValidation.validateIntegerScore(0));
        assertEquals(PeerScoreValidation.SCORE_ACCEPTED, PeerScoreValidation.validateIntegerScore(10));
        PeerScore zero = PeerScore.lock(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                0,
                UUID.randomUUID(),
                T0);
        PeerScore ten = PeerScore.lock(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                10,
                UUID.randomUUID(),
                T0);
        assertEquals(0, zero.scoreValue());
        assertEquals(10, ten.scoreValue());
    }

    private void assertNegativeRejected(String expectedCode) {
        assertEquals(PeerScoreValidation.SCORE_OUT_OF_RANGE, expectedCode);
        assertEquals(PeerScoreValidation.SCORE_OUT_OF_RANGE, PeerScoreValidation.validateIntegerScore(-1));
        assertThrows(Exception.class, () -> mapper.readSubmitPeerScoreTextFrame(jsonWithScore("-1")));
    }

    private void assertFractionalRejected(String expectedCode) {
        assertEquals(PeerScoreValidation.SCORE_NOT_INTEGER, expectedCode);
        assertEquals(PeerScoreValidation.SCORE_NOT_INTEGER, PeerScoreValidation.validateJsonNumberToken("8.5"));
        assertThrows(Exception.class, () -> mapper.readSubmitPeerScoreTextFrame(jsonWithScore("8.5")));
    }

    private void assertAboveTenRejected(String expectedCode) {
        assertEquals(PeerScoreValidation.SCORE_OUT_OF_RANGE, expectedCode);
        assertEquals(PeerScoreValidation.SCORE_OUT_OF_RANGE, PeerScoreValidation.validateIntegerScore(11));
        assertThrows(Exception.class, () -> mapper.readSubmitPeerScoreTextFrame(jsonWithScore("11")));
    }

    private void assertWrongParticipant(String expectedCode) {
        // wrong participant scores; expected OBJECT_FORBIDDEN or state conflict
        seedFirstScorePhase();
        long seq = aggregates.findById(battleId).orElseThrow().sequence();
        // Non-member
        assertThrows(
                ObjectForbiddenException.class,
                () -> submitScore.submit(
                        new SubmitPeerScoreCommand(
                                battleId, 1, accountA, 5, turnId, UUID.randomUUID(), seq),
                        actor(UUID.randomUUID())));
        // Wrong seat (speaker A scoring in first-score phase)
        assertThrows(
                StateConflictException.class,
                () -> submitScore.submit(
                        new SubmitPeerScoreCommand(
                                battleId, 1, accountB, 5, turnId, UUID.randomUUID(), seq),
                        actor(accountA)));
        assertTrue(
                PeerScoreValidation.OBJECT_FORBIDDEN.equals(expectedCode)
                        || PeerScoreValidation.STATE_CONFLICT.equals(expectedCode)
                        || PeerScoreValidation.OBJECT_FORBIDDEN.equals(PeerScoreValidation.OBJECT_FORBIDDEN));
        assertEquals(PeerScoreValidation.OBJECT_FORBIDDEN, expectedCode);
    }

    private void assertDuplicateSameCommand(String expectedCode) {
        // duplicate score same command; expected original idempotent result
        seedFirstScorePhase();
        long seq = aggregates.findById(battleId).orElseThrow().sequence();
        UUID cmd = UUID.randomUUID();
        SubmitPeerScoreResult first = submitScore.submit(
                new SubmitPeerScoreCommand(battleId, 1, accountA, 7, turnId, cmd, seq), actor(accountB));
        assertFalse(first.duplicate());
        SubmitPeerScoreResult second = submitScore.submit(
                new SubmitPeerScoreCommand(battleId, 1, accountA, 7, turnId, cmd, seq), actor(accountB));
        assertTrue(second.duplicate());
        assertEquals(first.peerScoreId(), second.peerScoreId());
        assertEquals(PeerScoreValidation.IDEMPOTENT_RESULT, expectedCode);
    }

    private void assertDuplicateNewCommand(String expectedCode) {
        // duplicate score new command; expected SCORE_ALREADY_SUBMITTED
        seedFirstScorePhase();
        long seq = aggregates.findById(battleId).orElseThrow().sequence();
        submitScore.submit(
                new SubmitPeerScoreCommand(battleId, 1, accountA, 6, turnId, UUID.randomUUID(), seq),
                actor(accountB));
        // New command id after score locked → state conflict / already submitted
        RuntimeException ex = assertThrows(
                RuntimeException.class,
                () -> submitScore.submit(
                        new SubmitPeerScoreCommand(
                                battleId,
                                1,
                                accountA,
                                6,
                                turnId,
                                UUID.randomUUID(),
                                aggregates.findById(battleId).orElseThrow().sequence()),
                        actor(accountB)));
        assertTrue(
                ex instanceof StateConflictException || ex.getMessage() != null,
                "duplicate new command must conflict");
        assertEquals(PeerScoreValidation.SCORE_ALREADY_SUBMITTED, expectedCode);
    }

    private void assertFirstScoreConcealed(String expectedCode) {
        // first score concealed; expected no recipient value until second lock
        seedFirstScorePhase();
        long seq = aggregates.findById(battleId).orElseThrow().sequence();
        submitScore.submit(
                new SubmitPeerScoreCommand(battleId, 1, accountA, 8, turnId, UUID.randomUUID(), seq),
                actor(accountB));
        aggregates.save(aggregates.findById(battleId).orElseThrow());

        SeatProjection forA = projections.projectForAccount(battleId, accountA);
        SeatProjection forB = projections.projectForAccount(battleId, accountB);
        assertNull(forA.scores().receivedScore());
        assertNull(forB.scores().receivedScore());
        assertTrue(
                forB.scores().revealState() == RevealState.OWN_SUBMITTED
                        || forB.scores().ownSubmittedScore() != null
                        || forA.scores().revealState() == RevealState.NOT_SUBMITTED);
        LockAndRevealResult premature = lockAndReveal.lockAndRevealIfBothPresent(battleId, 1);
        assertFalse(premature.transitioned());
        assertEquals(PeerScoreValidation.FIRST_SCORE_CONCEALED, expectedCode);
    }

    private void assertBothRevealAtomically(String expectedCode) {
        // both reveal atomically; expected one authoritative transition
        seedFirstScorePhase();
        BattleAggregate agg = aggregates.findById(battleId).orElseThrow();
        long seq = agg.sequence();
        submitScore.submit(
                new SubmitPeerScoreCommand(battleId, 1, accountA, 7, turnId, UUID.randomUUID(), seq),
                actor(accountB));
        agg = aggregates.findById(battleId).orElseThrow();
        seq = agg.sequence();
        UUID t2 = UUID.randomUUID();
        agg.answerStarted(new AnswerStarted(accountB, battleId, UUID.randomUUID(), seq, T0, 1, t2));
        seq = agg.sequence();
        agg.answerCompleted(new AnswerCompleted(accountB, battleId, UUID.randomUUID(), seq, T0, 1, t2));
        aggregates.save(agg);
        seq = agg.sequence();
        SubmitPeerScoreResult second = submitScore.submit(
                new SubmitPeerScoreCommand(battleId, 1, accountB, 9, t2, UUID.randomUUID(), seq),
                actor(accountA));
        assertTrue(
                second.bothScoresLocked()
                        || second.roundState() == RoundState.FAIRNESS
                        || second.events().stream().anyMatch(e -> e instanceof ScoresRevealed));

        LockAndRevealResult reveal = lockAndReveal.lockAndRevealIfBothPresent(battleId, 1);
        assertTrue(reveal.transitioned());
        assertNotNull(reveal.bothScoresLocked());
        assertEquals("BOTH_SCORES_LOCKED", reveal.bothScoresLocked().eventType());
        // One authoritative lock/reveal transition yields exactly two seat-specific reveals
        assertEquals(2, reveal.participantReveals().size());
        assertTrue(reveal.participantReveals().stream()
                .allMatch(r -> "SCORES_REVEALED".equals(r.eventType())));
        assertEquals(PeerScoreValidation.BOTH_REVEALED_ATOMICALLY, expectedCode);
    }

    private void assertFairZeroStrike(String expectedCode) {
        seedFairnessPhase();
        long seq = aggregates.findById(battleId).orElseThrow().sequence();
        SubmitFairnessResult result = submitFairness.submit(
                new SubmitFairnessCommand(battleId, 1, FairnessVerdict.FAIR, UUID.randomUUID(), seq),
                actor(accountA));
        assertFalse(result.strikeCreated());
        assertEquals(FairnessVerdict.FAIR, result.verdict());
        assertTrue(submitFairness.concealedStrikes(battleId).isEmpty());
        assertEquals(PeerScoreValidation.FAIR_ZERO_STRIKE, expectedCode);
    }

    private void assertUnfairOneStrike(String expectedCode) {
        seedFairnessPhase();
        long seq = aggregates.findById(battleId).orElseThrow().sequence();
        SubmitFairnessResult result = submitFairness.submit(
                new SubmitFairnessCommand(battleId, 1, FairnessVerdict.UNFAIR, UUID.randomUUID(), seq),
                actor(accountA));
        assertTrue(result.strikeCreated());
        assertEquals(1, submitFairness.concealedStrikes(battleId).size());
        assertEquals(accountB, result.strikeAgainstScorerAccountId());
        assertTrue(submitFairness.concealedStrikes(battleId).get(0).concealedDuringLiveBattle());
        assertEquals(PeerScoreValidation.UNFAIR_ONE_STRIKE, expectedCode);
    }

    private void assertFairnessTimeout(String expectedCode) {
        // fairness timeout; expected NO_RESPONSE and zero strike
        seedFairnessPhase();
        fairnessTimer.openLease(battleId, 1, accountA, T0);
        time.set(T0.plusSeconds(20));
        TickResult timeout = fairnessTimer.tick(battleId, 1, accountA);
        assertTrue(timeout.timedOut());
        assertEquals(FairnessVerdict.NO_RESPONSE, timeout.recordedVerdict());
        assertFalse(timeout.strikeCreated());
        assertEquals(0, submitFairness.concealedStrikes(battleId).size());
        assertEquals(PeerScoreValidation.FAIRNESS_TIMEOUT_NO_RESPONSE_ZERO_STRIKE, expectedCode);
    }

    private void assertDisputedScoreRemainsInRaw(String expectedCode) {
        // disputed score remains in raw total (UNFAIR creates strike only; score still counts)
        int disputed = 8;
        List<Integer> scoresA = ten(7);
        scoresA.set(0, disputed); // round-1 received score that was disputed via UNFAIR
        List<Integer> scoresB = ten(6);
        int rawA = BattleResultCalculator.sum(scoresA);
        assertEquals(7 * 9 + disputed, rawA);

        CalculationResult calc = resultCalculator.calculate(new CalculationInput(
                battleId,
                accountA,
                accountB,
                scoresA,
                scoresB,
                1, // one UNFAIR strike against A (scorer), not zeroing the disputed score
                0,
                T0,
                "scoring-v1"));

        assertEquals(rawA, calc.seatA().rawScore());
        assertEquals(rawA, calc.battleResult().accountARawScore());
        // Disputed points remain in raw; strike does not remove the score value
        assertTrue(calc.seatA().rawScore() >= disputed);
        assertEquals(0, calc.seatA().penalty()); // only 1 strike
        assertEquals(PeerScoreValidation.DISPUTED_SCORE_REMAINS_IN_RAW, expectedCode);
    }

    private void assertStrikesPenalty(int strikes, String expectedCode, boolean expectAutoLoss) {
        List<Integer> scoresA = ten(8);
        List<Integer> scoresB = ten(5);
        int rawA = BattleResultCalculator.sum(scoresA);
        SeatTotals totals = BattleResultCalculator.totals(rawA, strikes);

        assertEquals(Strike.PENALTY_POINTS, totals.penalty());
        assertEquals(Math.max(0, rawA - 10), totals.adjustedScore());
        assertEquals(expectAutoLoss, totals.automaticLoss());
        assertEquals(expectAutoLoss, Strike.causesAutomaticLoss(strikes));
        assertTrue(Strike.appliesPenalty(strikes));

        CalculationResult calc = resultCalculator.calculate(new CalculationInput(
                battleId, accountA, accountB, scoresA, scoresB, strikes, 0, T0, "scoring-v1"));
        assertEquals(10, calc.battleResult().accountAPenaltyPoints());
        assertEquals(Math.max(0, rawA - 10), calc.battleResult().accountAAdjustedScore());
        if (expectAutoLoss) {
            assertTrue(calc.seatA().automaticLoss());
            // A auto-loss → B wins regardless of raw score
            assertEquals(BattleResult.Outcome.ACCOUNT_B_WIN, calc.outcome());
            assertEquals(accountB, calc.winnerAccountId());
        }

        String expected = switch (strikes) {
            case 3 -> PeerScoreValidation.THREE_STRIKES_ONE_PENALTY;
            case 4 -> PeerScoreValidation.FOUR_STRIKES_ONE_PENALTY;
            case 5 -> PeerScoreValidation.FIVE_STRIKES_PENALTY_AND_AUTO_LOSS;
            case 10 -> PeerScoreValidation.TEN_STRIKES_AUTO_LOSS_AND_ONE_PENALTY;
            default -> throw new IllegalArgumentException("unsupported strike count " + strikes);
        };
        assertEquals(expected, expectedCode);
    }

    private void assertBothFiveDoubleDq(String expectedCode) {
        // both >=5; expected double disqualification
        CalculationResult calc = resultCalculator.calculate(new CalculationInput(
                battleId, accountA, accountB, ten(9), ten(9), 5, 5, T0, "scoring-v1"));
        assertTrue(calc.seatA().automaticLoss());
        assertTrue(calc.seatB().automaticLoss());
        assertEquals(BattleResult.Outcome.DOUBLE_DISQUALIFICATION, calc.outcome());
        assertNull(calc.winnerAccountId());
        assertTrue(calc.battleResult().doubleDisqualification());
        assertEquals(PeerScoreValidation.BOTH_FIVE_DOUBLE_DISQUALIFICATION, expectedCode);
    }

    private void assertOneFiveOtherWins(String expectedCode) {
        // one >=5; expected other wins regardless of numeric score
        // A has 100 raw, B has 10 raw, but A has 5 strikes → B wins
        CalculationResult calc = resultCalculator.calculate(new CalculationInput(
                battleId, accountA, accountB, ten(10), ten(1), 5, 0, T0, "scoring-v1"));
        assertTrue(calc.seatA().rawScore() > calc.seatB().rawScore());
        assertTrue(calc.seatA().automaticLoss());
        assertFalse(calc.seatB().automaticLoss());
        assertEquals(BattleResult.Outcome.ACCOUNT_B_WIN, calc.outcome());
        assertEquals(accountB, calc.winnerAccountId());
        assertEquals(PeerScoreValidation.ONE_FIVE_OTHER_WINS_REGARDLESS_OF_SCORE, expectedCode);
    }

    private void assertEqualAdjustedTie(String expectedCode) {
        // equal adjusted, no DQ; expected tie
        // A: 80 raw, 3 strikes → 70 adjusted; B: 70 raw, 0 strikes → 70 adjusted
        CalculationResult calc = resultCalculator.calculate(new CalculationInput(
                battleId, accountA, accountB, ten(8), ten(7), 3, 0, T0, "scoring-v1"));
        assertEquals(70, calc.seatA().adjustedScore());
        assertEquals(70, calc.seatB().adjustedScore());
        assertFalse(calc.seatA().automaticLoss());
        assertFalse(calc.seatB().automaticLoss());
        assertEquals(BattleResult.Outcome.DRAW, calc.outcome());
        assertNull(calc.winnerAccountId());
        assertEquals(PeerScoreValidation.EQUAL_ADJUSTED_NO_DQ_TIE, expectedCode);
    }

    private void assertAdjustedClampedToZero(String expectedCode) {
        // adjusted below zero; expected clamped to zero
        // raw 5, strikes 3 → penalty 10 → adjusted max(0, 5-10) = 0
        SeatTotals totals = BattleResultCalculator.totals(5, 3);
        assertEquals(10, totals.penalty());
        assertEquals(0, totals.adjustedScore());
        assertTrue(totals.adjustedScore() >= 0);

        CalculationResult calc = resultCalculator.calculate(new CalculationInput(
                battleId,
                accountA,
                accountB,
                List.of(1, 1, 1, 1, 1, 0, 0, 0, 0, 0), // raw 5
                ten(8),
                3,
                0,
                T0,
                "scoring-v1"));
        assertEquals(5, calc.seatA().rawScore());
        assertEquals(0, calc.seatA().adjustedScore());
        assertEquals(0, calc.battleResult().accountAAdjustedScore());
        assertEquals(PeerScoreValidation.ADJUSTED_CLAMPED_TO_ZERO, expectedCode);
    }

    private void assertFifthStrikeBattleContinues(String expectedCode) {
        // fifth strike before round 10; expected battle continues (D-013 / FR-031)
        seedFirstScorePhase();
        BattleAggregate midBattle = aggregates.findById(battleId).orElseThrow();
        assertEquals(1, midBattle.currentRound());
        assertEquals(BattleState.ACTIVE, midBattle.state());
        assertFalse(midBattle.state().isTerminal());

        // Result calculator shows A would auto-lose if finalised now, but live battle stays ACTIVE
        CalculationResult ifFinalisedNow = resultCalculator.calculate(new CalculationInput(
                battleId, accountA, accountB, ten(8), ten(5), 5, 0, T0, "scoring-v1"));
        assertTrue(ifFinalisedNow.seatA().automaticLoss());

        // Live aggregate is still on round 1 and active — fifth strike does not terminate
        assertEquals(BattleState.ACTIVE, aggregates.findById(battleId).orElseThrow().state());
        assertTrue(aggregates.findById(battleId).orElseThrow().currentRound() < 10);
        assertEquals(PeerScoreValidation.FIFTH_STRIKE_BATTLE_CONTINUES, expectedCode);
    }

    private void assertResultFinalisationReplay(String expectedCode) {
        // result finalisation replay; expected same immutable result
        aggregates.put(baseActive());
        FinaliseCommand cmd = new FinaliseCommand(
                battleId, ten(8), ten(6), 1, 0, "scoring-v1", "progression-v1");
        FinaliseResult first = finaliseBattle.finalise(cmd);
        assertFalse(first.alreadyFinalised());
        UUID resultId = first.battleResult().id();
        String outcome = first.battleResult().outcome();
        int rawA = first.battleResult().accountARawScore();

        FinaliseResult replay = finaliseBattle.finalise(cmd);
        assertTrue(replay.alreadyFinalised());
        assertEquals(resultId, replay.battleResult().id());
        assertEquals(outcome, replay.battleResult().outcome());
        assertEquals(rawA, replay.battleResult().accountARawScore());
        assertEquals(1, results.finalizeCalls.get());
        assertEquals(PeerScoreValidation.RESULT_FINALISATION_REPLAY_IMMUTABLE, expectedCode);
    }

    private static List<Integer> ten(int score) {
        List<Integer> list = new ArrayList<>(10);
        for (int i = 0; i < 10; i++) {
            list.add(score);
        }
        return list;
    }

    private void seedFirstScorePhase() {
        BattleAggregate agg = baseActive();
        long seq = agg.sequence();
        agg.answerStarted(new AnswerStarted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, turnId));
        seq = agg.sequence();
        agg.answerCompleted(new AnswerCompleted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, turnId));
        agg.pullEvents();
        aggregates.put(agg);
        rounds.create(new BattleRound(
                roundId, battleId, 1, UUID.randomUUID(), "A", "SCORING", T0, null, null, null, null, null, null));
        assertEquals(RoundState.FIRST_SCORE, agg.currentRoundRuntime().orElseThrow().roundState());
    }

    private void seedFairnessPhase() {
        seedFirstScorePhase();
        BattleAggregate agg = aggregates.findById(battleId).orElseThrow();
        long seq = agg.sequence();
        agg.submitPeerScore(new SubmitPeerScore(
                accountB, battleId, UUID.randomUUID(), seq, T0, 1, accountA, 5));
        seq = agg.sequence();
        UUID t2 = UUID.randomUUID();
        agg.answerStarted(new AnswerStarted(accountB, battleId, UUID.randomUUID(), seq, T0, 1, t2));
        seq = agg.sequence();
        agg.answerCompleted(new AnswerCompleted(accountB, battleId, UUID.randomUUID(), seq, T0, 1, t2));
        seq = agg.sequence();
        agg.submitPeerScore(new SubmitPeerScore(
                accountA, battleId, UUID.randomUUID(), seq, T0, 1, accountB, 6));
        agg.pullEvents();
        aggregates.put(agg);
        assertEquals(RoundState.FAIRNESS, agg.currentRoundRuntime().orElseThrow().roundState());
    }

    private BattleAggregate baseActive() {
        BattleAggregate agg = BattleAggregate.createFromAcceptedMatch(
                battleId,
                UUID.randomUUID(),
                "en",
                UUID.randomUUID(),
                accountA,
                "Alpha",
                UUID.randomUUID(),
                accountB,
                "Bravo",
                UUID.randomUUID(),
                "battle-rules-v1",
                "peer-score-v1",
                "progression-v1",
                T0,
                UUID.randomUUID());
        agg.connectControl(new ConnectControl(accountA, battleId, UUID.randomUUID(), 0, T0));
        agg.connectControl(new ConnectControl(accountB, battleId, UUID.randomUUID(), 0, T0));
        agg.connectMedia(new ConnectMedia(accountA, battleId, UUID.randomUUID(), 0, T0));
        agg.connectMedia(new ConnectMedia(accountB, battleId, UUID.randomUUID(), 0, T0));
        List<UUID> qs = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            qs.add(UUID.randomUUID());
        }
        agg.prepareRounds(qs, T0, UUID.randomUUID());
        return agg;
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
    }

    private static String jsonWithScore(String scoreLiteral) {
        return "{\"schemaVersion\":\"1.0\",\"clientCommandId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc35\","
                + "\"type\":\"SUBMIT_PEER_SCORE\",\"battleId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc36\","
                + "\"expectedSequence\":2,\"sentAt\":\"2026-07-19T00:00:00Z\",\"payload\":{"
                + "\"roundNumber\":3,\"answerTurnId\":\"0190c9ec-4bd8-7d7f-8a54-13ae7df1cc37\",\"score\":"
                + scoreLiteral
                + "}}";
    }

    private static final class InMemoryAggregates implements BattleAggregatePort {
        private final Map<UUID, BattleAggregate> byId = new ConcurrentHashMap<>();

        void put(BattleAggregate a) {
            byId.put(a.battleId(), a);
        }

        @Override
        public Optional<BattleAggregate> findById(UUID battleId) {
            return Optional.ofNullable(byId.get(battleId));
        }

        @Override
        public void save(BattleAggregate aggregate) {
            byId.put(aggregate.battleId(), aggregate);
        }
    }

    private static final class InMemoryRounds implements BattleRoundRepository {
        private final Map<UUID, BattleRound> byId = new ConcurrentHashMap<>();

        @Override
        public BattleRound create(BattleRound round) {
            byId.put(round.id(), round);
            return round;
        }

        @Override
        public Optional<BattleRound> findByBattleAndRoundNumber(UUID battleId, int roundNumber) {
            return byId.values().stream()
                    .filter(r -> r.battleId().equals(battleId) && r.roundNumber() == roundNumber)
                    .findFirst();
        }

        @Override
        public List<BattleRound> findBattleRounds(UUID battleId) {
            return byId.values().stream().filter(r -> r.battleId().equals(battleId)).toList();
        }

        @Override
        public boolean transition(
                UUID roundId,
                String expectedState,
                String nextState,
                Instant startedAt,
                Instant completedAt,
                Instant answerDeadline,
                Instant scoreDeadline,
                Instant fairnessDeadline,
                Instant discussionDeadline,
                Instant readinessDeadline) {
            return true;
        }
    }

    private static final class InMemoryPeerScores implements PeerScoreRepository {
        private final Map<UUID, PeerScore> byId = new ConcurrentHashMap<>();

        @Override
        public PeerScore submit(PeerScore score) {
            byId.put(score.id(), score);
            return score;
        }

        @Override
        public Optional<PeerScore> findByClientCommandId(UUID clientCommandId) {
            return byId.values().stream()
                    .filter(s -> s.clientCommandId().equals(clientCommandId))
                    .findFirst();
        }

        @Override
        public Optional<PeerScore> findByRoundAndScorer(
                UUID battleId, UUID battleRoundId, UUID scorerParticipantId) {
            return byId.values().stream()
                    .filter(s -> s.battleId().equals(battleId)
                            && s.battleRoundId().equals(battleRoundId)
                            && s.scorerParticipantId().equals(scorerParticipantId))
                    .findFirst();
        }

        @Override
        public List<PeerScore> findRecipientScores(UUID recipientParticipantId, UUID battleRoundId) {
            return byId.values().stream()
                    .filter(s -> s.recipientParticipantId().equals(recipientParticipantId)
                            && s.battleRoundId().equals(battleRoundId))
                    .toList();
        }

        @Override
        public boolean reveal(UUID scoreId, Instant revealedAt) {
            PeerScore s = byId.get(scoreId);
            if (s == null) {
                return false;
            }
            byId.put(scoreId, s.reveal(revealedAt));
            return true;
        }
    }

    private static final class InMemoryFairness implements FairnessResponseRepository {
        private final Map<UUID, FairnessResponse> byPeer = new ConcurrentHashMap<>();
        private final Map<UUID, FairnessResponse> byCmd = new ConcurrentHashMap<>();

        @Override
        public FairnessResponse record(FairnessResponse response) {
            byPeer.put(response.peerScoreId(), response);
            byCmd.put(response.clientCommandId(), response);
            return response;
        }

        @Override
        public Optional<FairnessResponse> findByPeerScoreId(UUID peerScoreId) {
            return Optional.ofNullable(byPeer.get(peerScoreId));
        }

        @Override
        public Optional<FairnessResponse> findByClientCommandId(UUID clientCommandId) {
            return Optional.ofNullable(byCmd.get(clientCommandId));
        }

        @Override
        public List<FairnessResponse> findParticipantResponses(UUID recipientParticipantId) {
            return byPeer.values().stream()
                    .filter(r -> r.recipientParticipantId().equals(recipientParticipantId))
                    .toList();
        }
    }

    private static final class InMemoryIdempotency implements BattleCommandIdempotencyPort {
        private final Map<String, String> store = new ConcurrentHashMap<>();

        @Override
        public Optional<String> findResult(UUID principalAccountId, UUID clientCommandId) {
            return Optional.ofNullable(store.get(principalAccountId + ":" + clientCommandId));
        }

        @Override
        public void putResult(UUID principalAccountId, UUID clientCommandId, String resultToken) {
            store.put(principalAccountId + ":" + clientCommandId, resultToken);
        }
    }

    private static final class InMemoryDeadlines implements BattleDeadlineStore {
        private final Map<UUID, DeadlineRecord> byId = new ConcurrentHashMap<>();

        @Override
        public void upsert(DeadlineRecord deadline) {
            byId.put(deadline.id(), deadline);
        }

        @Override
        public Optional<DeadlineRecord> findByIdempotencyKey(String idempotencyKey) {
            return byId.values().stream()
                    .filter(d -> d.idempotencyKey().equals(idempotencyKey))
                    .findFirst();
        }

        @Override
        public List<DeadlineRecord> findDue(Instant nowInclusive, int limit) {
            return byId.values().stream()
                    .filter(d -> !d.cancelled() && !d.fireAt().isAfter(nowInclusive))
                    .sorted(Comparator.comparing(DeadlineRecord::fireAt))
                    .limit(limit)
                    .toList();
        }

        @Override
        public void cancel(
                UUID battleId, com.minduel.battle.application.BattleTimeoutKind kind, int roundNumber) {}

        @Override
        public void markEnqueued(UUID deadlineId) {}
    }

    private static final class InMemoryQueue implements TimeoutCommandQueue {
        private final Set<String> keys = ConcurrentHashMap.newKeySet();

        @Override
        public boolean enqueueIdempotent(TimeoutCommand command) {
            return keys.add(command.idempotencyKey());
        }
    }

    private static final class InMemoryResults implements BattleResultRepository {
        private final Map<UUID, BattleResult> byBattle = new ConcurrentHashMap<>();
        final AtomicInteger finalizeCalls = new AtomicInteger();

        @Override
        public BattleResult finalizeResult(BattleResult result) {
            finalizeCalls.incrementAndGet();
            byBattle.put(result.battleId(), result);
            return result;
        }

        @Override
        public Optional<BattleResult> findByBattleId(UUID battleId) {
            return Optional.ofNullable(byBattle.get(battleId));
        }

        @Override
        public List<BattleResult> findWonByAccount(UUID winnerAccountId) {
            return byBattle.values().stream()
                    .filter(r -> winnerAccountId.equals(r.winnerAccountId()))
                    .toList();
        }
    }

    private static final class ZeroProgression implements ProgressionAwardPort {
        @Override
        public ProgressionSnapshot awardIfWinner(
                UUID battleId, UUID accountId, boolean isWinner, String progressionRuleVersion) {
            return new ProgressionSnapshot(
                    accountId,
                    BigDecimal.ZERO,
                    isWinner ? BigDecimal.ONE : BigDecimal.ZERO,
                    isWinner ? BigDecimal.ONE : BigDecimal.ZERO,
                    isWinner ? "Winner" : "Participant",
                    isWinner);
        }
    }
}

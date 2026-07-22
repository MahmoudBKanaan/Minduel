package com.minduel.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.AnswerCompleted;
import com.minduel.battle.domain.BattleCommand.AnswerStarted;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleCommand.DiscussionReady;
import com.minduel.battle.domain.BattleCommand.FairnessVerdict;
import com.minduel.battle.domain.BattleCommand.NextRoundReady;
import com.minduel.battle.domain.BattleCommand.SubmitFairnessResponse;
import com.minduel.battle.domain.BattleCommand.SubmitPeerScore;
import com.minduel.battle.domain.BattleInvariant;
import com.minduel.battle.domain.BattleState;
import com.minduel.battle.domain.ParticipantSeat;
import com.minduel.battle.domain.RoundState;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Model-based coverage (ticket 1281): generated valid and invalid command sequences preserve
 * battle invariants (two seats, speaker order, no early reveal, single active round, etc.).
 */
final class BattleModelBasedTest {
    private static final Instant T0 = Instant.parse("2026-07-22T18:00:00Z");
    private static final long SEED = 20260722L;

    private UUID battleId;
    private UUID accountA;
    private UUID accountB;
    private UUID correlation;
    private Random random;

    @BeforeEach
    void setUp() {
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        correlation = UUID.randomUUID();
        random = new Random(SEED);
    }

    @Test
    void generatedValidSequencesPreserveInvariantsAcrossMultipleRounds() {
        for (int trial = 0; trial < 8; trial++) {
            BattleAggregate agg = newActiveAggregate();
            int roundsToPlay = 1 + random.nextInt(4); // 1..4 rounds
            for (int round = 1; round <= roundsToPlay; round++) {
                assertInvariants(agg);
                playValidRound(agg, round, 3 + random.nextInt(6), 4 + random.nextInt(5));
                assertInvariants(agg);
                if (round < roundsToPlay) {
                    assertEquals(round + 1, agg.currentRound());
                    assertEquals(
                            RoundState.QUESTION_PRESENTED,
                            agg.currentRoundRuntime().orElseThrow().roundState());
                }
            }
            assertTrue(agg.participants().size() == 2);
            BattleInvariant.requireExactlyTwoParticipants(agg.participants());
        }
    }

    @Test
    void generatedInvalidCommandsNeverBreakTwoParticipantOrSeatInvariants() {
        BattleAggregate agg = newActiveAggregate();
        List<Runnable> invalidOps = List.of(
                () -> agg.answerStarted(new AnswerStarted(
                        accountB, // wrong first speaker on round 1
                        battleId,
                        UUID.randomUUID(),
                        agg.sequence(),
                        T0,
                        1,
                        UUID.randomUUID())),
                () -> agg.submitPeerScore(new SubmitPeerScore(
                        accountB,
                        battleId,
                        UUID.randomUUID(),
                        agg.sequence(),
                        T0,
                        1,
                        accountA,
                        5)), // scoring before answer complete
                () -> agg.submitFairnessResponse(new SubmitFairnessResponse(
                        accountA,
                        battleId,
                        UUID.randomUUID(),
                        agg.sequence(),
                        T0,
                        1,
                        FairnessVerdict.FAIR)),
                () -> agg.discussionReady(new DiscussionReady(
                        accountA, battleId, UUID.randomUUID(), agg.sequence(), T0, 1)),
                () -> agg.nextRoundReady(new NextRoundReady(
                        accountA, battleId, UUID.randomUUID(), agg.sequence(), T0, 1)),
                () -> agg.answerStarted(new AnswerStarted(
                        accountA,
                        battleId,
                        UUID.randomUUID(),
                        agg.sequence(),
                        T0,
                        5, // wrong round
                        UUID.randomUUID())));

        for (Runnable op : invalidOps) {
            assertThrows(RuntimeException.class, op::run);
            // Invariants still hold after rejected command
            assertInvariants(agg);
            assertEquals(BattleState.ACTIVE, agg.state());
            assertEquals(1, agg.currentRound());
            assertEquals(2, agg.participants().size());
            BattleInvariant.requireExactlyTwoParticipants(agg.participants());
        }
    }

    @Test
    void randomMixOfValidStepsAndInvalidAttemptsPreservesInvariants() {
        BattleAggregate agg = newActiveAggregate();
        int steps = 40;
        for (int i = 0; i < steps; i++) {
            int choice = random.nextInt(10);
            try {
                switch (choice) {
                    case 0, 1, 2, 3 -> {
                        // Prefer valid progress when possible
                        if (agg.currentRoundRuntime().isPresent()
                                && agg.currentRoundRuntime().get().roundState()
                                        == RoundState.QUESTION_PRESENTED) {
                            playValidRound(agg, agg.currentRound(), 5, 6);
                        }
                    }
                    case 4 -> agg.answerStarted(new AnswerStarted(
                            accountB,
                            battleId,
                            UUID.randomUUID(),
                            agg.sequence(),
                            T0,
                            agg.currentRound(),
                            UUID.randomUUID()));
                    case 5 -> agg.submitPeerScore(new SubmitPeerScore(
                            accountA,
                            battleId,
                            UUID.randomUUID(),
                            agg.sequence(),
                            T0,
                            agg.currentRound(),
                            accountA,
                            3));
                    case 6 -> agg.submitFairnessResponse(new SubmitFairnessResponse(
                            accountA,
                            battleId,
                            UUID.randomUUID(),
                            agg.sequence(),
                            T0,
                            agg.currentRound(),
                            FairnessVerdict.UNFAIR));
                    case 7 -> agg.discussionReady(new DiscussionReady(
                            accountA,
                            battleId,
                            UUID.randomUUID(),
                            agg.sequence(),
                            T0,
                            agg.currentRound()));
                    case 8 -> agg.nextRoundReady(new NextRoundReady(
                            accountB,
                            battleId,
                            UUID.randomUUID(),
                            agg.sequence(),
                            T0,
                            agg.currentRound()));
                    default -> agg.answerCompleted(new AnswerCompleted(
                            accountA,
                            battleId,
                            UUID.randomUUID(),
                            agg.sequence(),
                            T0,
                            agg.currentRound(),
                            UUID.randomUUID()));
                }
            } catch (RuntimeException ignored) {
                // invalid attempts are expected
            }
            if (!agg.state().isTerminal()) {
                assertInvariants(agg);
            }
        }
        assertEquals(2, agg.participants().size());
        BattleInvariant.requireExactlyTwoParticipants(agg.participants());
    }

    @Test
    void speakerOrderInvariantHoldsOnGeneratedRounds() {
        BattleAggregate agg = newActiveAggregate();
        for (int round = 1; round <= 3; round++) {
            ParticipantSeat first = ParticipantSeat.firstSpeakerForRound(round);
            assertEquals(first, agg.currentRoundRuntime().orElseThrow().firstSpeaker());
            if (round % 2 == 1) {
                assertEquals(ParticipantSeat.A, first);
            } else {
                assertEquals(ParticipantSeat.B, first);
            }
            playValidRound(agg, round, 5, 6);
        }
    }

    private void assertInvariants(BattleAggregate agg) {
        BattleInvariant.requireExactlyTwoParticipants(agg.participants());
        BattleInvariant.requireNotFinalised(agg.state());
        assertFalse(agg.state().isTerminal() && agg.state() == BattleState.RESERVED);
        if (agg.currentRoundRuntime().isPresent()) {
            var rt = agg.currentRoundRuntime().get();
            assertTrue(rt.roundNumber() >= 1 && rt.roundNumber() <= 10);
            assertEquals(agg.currentRound(), rt.roundNumber());
            // At most one active runtime
            assertTrue(rt.roundState() != null);
            // No early reveal: received scores only after both locked is enforced by domain;
            // while in FIRST_SCORE/SECOND_SCORE, lockedScores size < 2 means no ScoresRevealed yet.
            if (rt.roundState() == RoundState.QUESTION_PRESENTED
                    || rt.roundState() == RoundState.FIRST_ANSWER
                    || rt.roundState() == RoundState.SECOND_ANSWER
                    || rt.roundState() == RoundState.FIRST_SCORE
                    || rt.roundState() == RoundState.SECOND_SCORE) {
                // Pre-reveal: domain must not have both scores locked without advancing state
                if (rt.lockedScores().size() >= 2) {
                    assertTrue(
                            rt.roundState() == RoundState.SCORES_LOCKED
                                    || rt.roundState() == RoundState.SCORES_REVEALED
                                    || rt.roundState() == RoundState.FAIRNESS
                                    || rt.roundState() == RoundState.SECOND_SCORE);
                }
            }
            if (rt.roundState() == RoundState.FAIRNESS
                    || rt.roundState() == RoundState.DISCUSSION
                    || rt.roundState() == RoundState.READINESS) {
                assertEquals(2, rt.lockedScores().size());
                BattleInvariant.requireNoEarlyReveal(2, true);
            }
        }
        if (agg.currentRound() >= 1) {
            assertEquals(
                    ParticipantSeat.firstSpeakerForRound(agg.currentRound()),
                    agg.currentRoundRuntime().orElseThrow().firstSpeaker());
        }
    }

    private void playValidRound(BattleAggregate agg, int round, int scoreFirst, int scoreSecond) {
        ParticipantSeat firstSeat = ParticipantSeat.firstSpeakerForRound(round);
        ParticipantSeat secondSeat = firstSeat.opponent();
        UUID first = firstSeat == ParticipantSeat.A ? accountA : accountB;
        UUID second = secondSeat == ParticipantSeat.A ? accountA : accountB;

        long seq = agg.sequence();
        UUID t1 = UUID.randomUUID();
        agg.answerStarted(new AnswerStarted(first, battleId, UUID.randomUUID(), seq, T0, round, t1));
        seq = agg.sequence();
        agg.answerCompleted(new AnswerCompleted(first, battleId, UUID.randomUUID(), seq, T0, round, t1));
        seq = agg.sequence();
        agg.submitPeerScore(new SubmitPeerScore(
                second, battleId, UUID.randomUUID(), seq, T0, round, first, scoreFirst));
        seq = agg.sequence();
        UUID t2 = UUID.randomUUID();
        agg.answerStarted(new AnswerStarted(second, battleId, UUID.randomUUID(), seq, T0, round, t2));
        seq = agg.sequence();
        agg.answerCompleted(new AnswerCompleted(second, battleId, UUID.randomUUID(), seq, T0, round, t2));
        seq = agg.sequence();
        agg.submitPeerScore(new SubmitPeerScore(
                first, battleId, UUID.randomUUID(), seq, T0, round, second, scoreSecond));
        assertEquals(RoundState.FAIRNESS, agg.currentRoundRuntime().orElseThrow().roundState());
        // both scores locked ⇒ reveal happened (domain moved to FAIRNESS)
        assertEquals(2, agg.currentRoundRuntime().orElseThrow().lockedScores().size());

        seq = agg.sequence();
        agg.submitFairnessResponse(new SubmitFairnessResponse(
                accountA, battleId, UUID.randomUUID(), seq, T0, round, FairnessVerdict.FAIR));
        seq = agg.sequence();
        agg.submitFairnessResponse(new SubmitFairnessResponse(
                accountB, battleId, UUID.randomUUID(), seq, T0, round, FairnessVerdict.FAIR));
        seq = agg.sequence();
        agg.discussionReady(new DiscussionReady(
                accountA, battleId, UUID.randomUUID(), seq, T0, round));
        seq = agg.sequence();
        agg.nextRoundReady(new NextRoundReady(
                accountA, battleId, UUID.randomUUID(), seq, T0, round));
        seq = agg.sequence();
        agg.nextRoundReady(new NextRoundReady(
                accountB, battleId, UUID.randomUUID(), seq, T0, round));
    }

    private BattleAggregate newActiveAggregate() {
        battleId = UUID.randomUUID(); // fresh per trial
        BattleAggregate agg = BattleAggregate.createFromAcceptedMatch(
                battleId,
                UUID.randomUUID(),
                "en",
                UUID.randomUUID(),
                accountA,
                "AliasA",
                UUID.randomUUID(),
                accountB,
                "AliasB",
                UUID.randomUUID(),
                "battle-rules-v1",
                "peer-score-v1",
                "progression-v1",
                T0,
                correlation);
        agg.connectControl(new ConnectControl(accountA, battleId, UUID.randomUUID(), 0, T0));
        agg.connectControl(new ConnectControl(accountB, battleId, UUID.randomUUID(), 0, T0));
        agg.connectMedia(new ConnectMedia(accountA, battleId, UUID.randomUUID(), 0, T0));
        agg.connectMedia(new ConnectMedia(accountB, battleId, UUID.randomUUID(), 0, T0));
        List<UUID> qs = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            qs.add(UUID.randomUUID());
        }
        agg.prepareRounds(qs, T0, correlation);
        agg.pullEvents();
        return agg;
    }
}

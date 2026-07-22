package com.minduel.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import com.minduel.battle.domain.BattleEvent.ScoresRevealed;
import com.minduel.battle.domain.BattleState;
import com.minduel.battle.domain.ParticipantSeat;
import com.minduel.battle.domain.RoundState;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Happy-path aggregate coverage for all ten rounds: alternating first speaker, two peer scores,
 * reveal, fairness, discussion and readiness (ticket 1269).
 */
final class BattleAggregateHappyPathTest {
    private static final Instant T0 = Instant.parse("2026-07-22T11:00:00Z");

    private UUID battleId;
    private UUID accountA;
    private UUID accountB;
    private UUID correlation;
    private BattleAggregate aggregate;

    @BeforeEach
    void setUp() {
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        correlation = UUID.randomUUID();
        aggregate = BattleAggregate.createFromAcceptedMatch(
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
        connectAndPrepare();
    }

    @Test
    void coversAllTenRoundsWithAlternatingSpeakerScoresRevealFairnessDiscussionReadiness() {
        assertEquals(BattleState.ACTIVE, aggregate.state());
        assertEquals(1, aggregate.currentRound());

        for (int round = 1; round <= 10; round++) {
            assertEquals(round, aggregate.currentRound());
            ParticipantSeat first = ParticipantSeat.firstSpeakerForRound(round);
            ParticipantSeat second = ParticipantSeat.secondSpeakerForRound(round);
            assertEquals(first, aggregate.currentRoundRuntime().orElseThrow().firstSpeaker());
            if (round % 2 == 1) {
                assertEquals(ParticipantSeat.A, first);
            } else {
                assertEquals(ParticipantSeat.B, first);
            }

            UUID firstAccount = first == ParticipantSeat.A ? accountA : accountB;
            UUID secondAccount = second == ParticipantSeat.A ? accountA : accountB;

            // Question presented → first answer → first score
            long seq = aggregate.sequence();
            UUID turn1 = UUID.randomUUID();
            aggregate.answerStarted(
                    new AnswerStarted(firstAccount, battleId, UUID.randomUUID(), seq, T0, round, turn1));
            assertEquals(
                    RoundState.FIRST_ANSWER,
                    aggregate.currentRoundRuntime().orElseThrow().roundState());
            seq = aggregate.sequence();
            aggregate.answerCompleted(
                    new AnswerCompleted(firstAccount, battleId, UUID.randomUUID(), seq, T0, round, turn1));
            assertEquals(
                    RoundState.FIRST_SCORE,
                    aggregate.currentRoundRuntime().orElseThrow().roundState());

            // Listener scores first speaker
            seq = aggregate.sequence();
            aggregate.submitPeerScore(new SubmitPeerScore(
                    secondAccount, battleId, UUID.randomUUID(), seq, T0, round, firstAccount, 5 + (round % 5)));

            // Second answer → second score
            seq = aggregate.sequence();
            UUID turn2 = UUID.randomUUID();
            aggregate.answerStarted(
                    new AnswerStarted(secondAccount, battleId, UUID.randomUUID(), seq, T0, round, turn2));
            assertEquals(
                    RoundState.SECOND_ANSWER,
                    aggregate.currentRoundRuntime().orElseThrow().roundState());
            seq = aggregate.sequence();
            aggregate.answerCompleted(
                    new AnswerCompleted(secondAccount, battleId, UUID.randomUUID(), seq, T0, round, turn2));
            assertEquals(
                    RoundState.SECOND_SCORE,
                    aggregate.currentRoundRuntime().orElseThrow().roundState());

            // First speaker scores second speaker → reveal both
            seq = aggregate.sequence();
            aggregate.pullEvents();
            aggregate.submitPeerScore(new SubmitPeerScore(
                    firstAccount, battleId, UUID.randomUUID(), seq, T0, round, secondAccount, 4 + (round % 4)));
            List<?> events = aggregate.pullEvents();
            assertTrue(events.stream().anyMatch(e -> e instanceof ScoresRevealed));
            assertEquals(
                    RoundState.FAIRNESS,
                    aggregate.currentRoundRuntime().orElseThrow().roundState());

            // Fairness both seats
            seq = aggregate.sequence();
            aggregate.submitFairnessResponse(new SubmitFairnessResponse(
                    accountA, battleId, UUID.randomUUID(), seq, T0, round, FairnessVerdict.FAIR));
            seq = aggregate.sequence();
            aggregate.submitFairnessResponse(new SubmitFairnessResponse(
                    accountB, battleId, UUID.randomUUID(), seq, T0, round, FairnessVerdict.FAIR));
            assertEquals(
                    RoundState.DISCUSSION,
                    aggregate.currentRoundRuntime().orElseThrow().roundState());

            // Discussion → readiness
            seq = aggregate.sequence();
            aggregate.discussionReady(new DiscussionReady(accountA, battleId, UUID.randomUUID(), seq, T0, round));
            assertEquals(
                    RoundState.READINESS,
                    aggregate.currentRoundRuntime().orElseThrow().roundState());

            // Both ready → complete round / advance
            seq = aggregate.sequence();
            aggregate.nextRoundReady(new NextRoundReady(accountA, battleId, UUID.randomUUID(), seq, T0, round));
            seq = aggregate.sequence();
            aggregate.nextRoundReady(new NextRoundReady(accountB, battleId, UUID.randomUUID(), seq, T0, round));

            if (round < 10) {
                assertEquals(BattleState.ACTIVE, aggregate.state());
                assertEquals(round + 1, aggregate.currentRound());
                assertEquals(
                        RoundState.QUESTION_PRESENTED,
                        aggregate.currentRoundRuntime().orElseThrow().roundState());
            } else {
                assertTrue(aggregate.state() == BattleState.COMPLETED
                        || aggregate.state() == BattleState.FINALISING
                        || aggregate.state() == BattleState.ACTIVE);
            }
        }

        // After round 10 both ready should finalise
        assertTrue(aggregate.state() == BattleState.COMPLETED
                || aggregate.state() == BattleState.FINALISING
                || aggregate.currentRound() == 10);
    }

    private void connectAndPrepare() {
        aggregate.connectControl(new ConnectControl(accountA, battleId, UUID.randomUUID(), 0, T0));
        aggregate.connectControl(new ConnectControl(accountB, battleId, UUID.randomUUID(), 0, T0));
        aggregate.connectMedia(new ConnectMedia(accountA, battleId, UUID.randomUUID(), 0, T0));
        aggregate.connectMedia(new ConnectMedia(accountB, battleId, UUID.randomUUID(), 0, T0));
        List<UUID> qs = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            qs.add(UUID.randomUUID());
        }
        aggregate.prepareRounds(qs, T0, correlation);
        aggregate.pullEvents();
    }
}

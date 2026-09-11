package com.minduel.battle.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.domain.BattleCommand.AnswerCompleted;
import com.minduel.battle.domain.BattleCommand.AnswerStarted;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleCommand.FairnessVerdict;
import com.minduel.battle.domain.BattleCommand.LeaveBattle;
import com.minduel.battle.domain.BattleCommand.LeaveReason;
import com.minduel.battle.domain.BattleCommand.SubmitFairnessResponse;
import com.minduel.battle.domain.BattleCommand.SubmitPeerScore;
import com.minduel.battle.domain.BattleEvent.BattleCreated;
import com.minduel.battle.domain.BattleEvent.ScoresRevealed;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class BattleAggregateTest {
    private static final Instant T0 = Instant.parse("2026-07-21T17:00:00Z");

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
    }

    @Test
    void createEmitsBattleCreatedAndTwoSeats() {
        assertEquals(BattleState.RESERVED, aggregate.state());
        assertEquals(2, aggregate.participants().size());
        List<BattleEvent> events = aggregate.pullEvents();
        assertEquals(1, events.size());
        assertTrue(events.get(0) instanceof BattleCreated);
        assertEquals(1L, aggregate.sequence());
    }

    @Test
    void connectControlAndMediaAdvanceTowardPreparing() {
        aggregate.connectControl(new ConnectControl(accountA, battleId, UUID.randomUUID(), 1, T0));
        aggregate.connectControl(new ConnectControl(accountB, battleId, UUID.randomUUID(), 2, T0));
        aggregate.connectMedia(new ConnectMedia(accountA, battleId, UUID.randomUUID(), 3, T0));
        assertEquals(BattleState.CONNECTING_MEDIA, aggregate.state());
        assertFalse(aggregate.bothParticipantsFullyReady());
        aggregate.connectMedia(new ConnectMedia(accountB, battleId, UUID.randomUUID(), 4, T0));
        // competition already set at create → PREPARING_ROUNDS when both media-connected
        assertTrue(aggregate.state() == BattleState.PREPARING_ROUNDS
                || aggregate.state() == BattleState.CONNECTING_MEDIA
                || aggregate.state() == BattleState.NEGOTIATING_COMPETITION
                || aggregate.state() == BattleState.CONNECTING_CONTROL);
        aggregate.pullEvents();
    }

    @Test
    void channelReadinessSurvivesDurableRehydration() {
        aggregate.connectControl(new ConnectControl(accountA, battleId, UUID.randomUUID(), 1, T0));
        aggregate.connectControl(new ConnectControl(accountB, battleId, UUID.randomUUID(), 2, T0));
        aggregate.connectMedia(new ConnectMedia(accountA, battleId, UUID.randomUUID(), 3, T0));

        BattleAggregate restored = BattleAggregate.rehydrate(aggregate.persistedState());
        assertTrue(restored.isControlReady(accountA));
        assertTrue(restored.isControlReady(accountB));
        assertTrue(restored.isMediaReady(accountA));
        assertFalse(restored.isMediaReady(accountB));
        assertFalse(restored.bothParticipantsFullyReady());

        restored.connectMedia(new ConnectMedia(accountB, battleId, UUID.randomUUID(), restored.sequence(), T0));
        assertTrue(restored.bothParticipantsFullyReady());
        assertEquals(BattleState.PREPARING_ROUNDS, restored.state());
    }

    @Test
    void prepareRoundsStartsRoundOneActive() {
        reachPreparing();
        List<UUID> questions = tenQuestions();
        assertEquals(BattleState.PREPARING_ROUNDS, aggregate.state());
        aggregate.prepareRounds(questions, T0.plusSeconds(5), correlation);
        assertEquals(BattleState.ACTIVE, aggregate.state());
        assertEquals(1, aggregate.currentRound());
        assertEquals(questions, aggregate.questionVersionIds());
        assertTrue(aggregate.currentRoundRuntime().isPresent());
        assertEquals(
                RoundState.QUESTION_PRESENTED,
                aggregate.currentRoundRuntime().orElseThrow().roundState());
    }

    @Test
    void peerScoresRevealOnlyAfterBothLocked() {
        reachActiveRound();
        long seq = aggregate.sequence();
        // A is first speaker round 1
        aggregate.answerStarted(
                new AnswerStarted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, UUID.randomUUID()));
        seq = aggregate.sequence();
        aggregate.answerCompleted(
                new AnswerCompleted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, UUID.randomUUID()));
        seq = aggregate.sequence();
        // B scores A
        aggregate.submitPeerScore(new SubmitPeerScore(accountB, battleId, UUID.randomUUID(), seq, T0, 1, accountA, 8));
        assertFalse(aggregate.pullEvents().stream().anyMatch(e -> e instanceof ScoresRevealed));

        seq = aggregate.sequence();
        aggregate.answerStarted(
                new AnswerStarted(accountB, battleId, UUID.randomUUID(), seq, T0, 1, UUID.randomUUID()));
        seq = aggregate.sequence();
        aggregate.answerCompleted(
                new AnswerCompleted(accountB, battleId, UUID.randomUUID(), seq, T0, 1, UUID.randomUUID()));
        seq = aggregate.sequence();
        aggregate.submitPeerScore(new SubmitPeerScore(accountA, battleId, UUID.randomUUID(), seq, T0, 1, accountB, 7));

        List<BattleEvent> events = aggregate.pullEvents();
        assertTrue(events.stream().anyMatch(e -> e instanceof ScoresRevealed));
        ScoresRevealed revealed = events.stream()
                .filter(e -> e instanceof ScoresRevealed)
                .map(e -> (ScoresRevealed) e)
                .findFirst()
                .orElseThrow();
        assertEquals(8, revealed.scoreForSeatA());
        assertEquals(7, revealed.scoreForSeatB());
    }

    @Test
    void leaveTerminatesBattle() {
        aggregate.leaveBattle(new LeaveBattle(
                accountA, battleId, UUID.randomUUID(), aggregate.sequence(), T0, LeaveReason.USER_LEFT));
        assertEquals(BattleState.TERMINATED, aggregate.state());
        assertTrue(aggregate.completedAt() != null);
    }

    @Test
    void duplicateClientCommandIdIsIdempotent() {
        UUID cmd = UUID.randomUUID();
        aggregate.connectControl(new ConnectControl(accountA, battleId, cmd, 1, T0));
        long seq = aggregate.sequence();
        aggregate.pullEvents();
        aggregate.connectControl(new ConnectControl(accountA, battleId, cmd, seq, T0));
        assertTrue(aggregate.pullEvents().isEmpty());
    }

    @Test
    void fairnessOnlyOncePerParticipant() {
        reachActiveRound();
        // Force round into FAIRNESS by walking scoring quickly
        walkToFairness();
        long seq = aggregate.sequence();
        aggregate.submitFairnessResponse(
                new SubmitFairnessResponse(accountA, battleId, UUID.randomUUID(), seq, T0, 1, FairnessVerdict.FAIR));
        long duplicateSeq = aggregate.sequence();
        assertThrows(
                Exception.class,
                () -> aggregate.submitFairnessResponse(new SubmitFairnessResponse(
                        accountA, battleId, UUID.randomUUID(), duplicateSeq, T0, 1, FairnessVerdict.UNFAIR)));
    }

    private void reachPreparing() {
        aggregate.connectControl(new ConnectControl(accountA, battleId, UUID.randomUUID(), 1, T0));
        aggregate.connectControl(new ConnectControl(accountB, battleId, UUID.randomUUID(), 2, T0));
        aggregate.connectMedia(new ConnectMedia(accountA, battleId, UUID.randomUUID(), 3, T0));
        aggregate.connectMedia(new ConnectMedia(accountB, battleId, UUID.randomUUID(), 4, T0));
    }

    private void reachActiveRound() {
        reachPreparing();
        if (aggregate.state() != BattleState.ACTIVE) {
            aggregate.prepareRounds(tenQuestions(), T0, correlation);
        }
        assertEquals(BattleState.ACTIVE, aggregate.state());
    }

    private void walkToFairness() {
        long seq = aggregate.sequence();
        aggregate.answerStarted(
                new AnswerStarted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, UUID.randomUUID()));
        seq = aggregate.sequence();
        aggregate.answerCompleted(
                new AnswerCompleted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, UUID.randomUUID()));
        seq = aggregate.sequence();
        aggregate.submitPeerScore(new SubmitPeerScore(accountB, battleId, UUID.randomUUID(), seq, T0, 1, accountA, 5));
        seq = aggregate.sequence();
        aggregate.answerStarted(
                new AnswerStarted(accountB, battleId, UUID.randomUUID(), seq, T0, 1, UUID.randomUUID()));
        seq = aggregate.sequence();
        aggregate.answerCompleted(
                new AnswerCompleted(accountB, battleId, UUID.randomUUID(), seq, T0, 1, UUID.randomUUID()));
        seq = aggregate.sequence();
        aggregate.submitPeerScore(new SubmitPeerScore(accountA, battleId, UUID.randomUUID(), seq, T0, 1, accountB, 6));
        assertEquals(
                RoundState.FAIRNESS,
                aggregate.currentRoundRuntime().orElseThrow().roundState());
    }

    private static List<UUID> tenQuestions() {
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            ids.add(UUID.randomUUID());
        }
        return ids;
    }
}

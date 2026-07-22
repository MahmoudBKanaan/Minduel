package com.minduel.battle;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.AnswerCompleted;
import com.minduel.battle.domain.BattleCommand.AnswerStarted;
import com.minduel.battle.domain.BattleCommand.CastCompetitionVote;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleCommand.DiscussionReady;
import com.minduel.battle.domain.BattleCommand.FairnessVerdict;
import com.minduel.battle.domain.BattleCommand.NextRoundReady;
import com.minduel.battle.domain.BattleCommand.SubmitFairnessResponse;
import com.minduel.battle.domain.BattleCommand.SubmitPeerScore;
import com.minduel.battle.domain.BattleState;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Invalid command sequencing: every command type rejected in illegal states (ticket 1270).
 */
final class BattleAggregateInvalidSequenceTest {
    private static final Instant T0 = Instant.parse("2026-07-22T12:00:00Z");

    private UUID battleId;
    private UUID accountA;
    private UUID accountB;
    private UUID correlation;
    private BattleAggregate reserved;

    @BeforeEach
    void setUp() {
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        correlation = UUID.randomUUID();
        reserved = create(UUID.randomUUID());
    }

    @Test
    void answerCommandsIllegalInReservedState() {
        assertRejects(
                reserved,
                a -> a.answerStarted(
                        new AnswerStarted(accountA, battleId, UUID.randomUUID(), 0, T0, 1, UUID.randomUUID())));
        assertRejects(
                reserved,
                a -> a.answerCompleted(
                        new AnswerCompleted(accountA, battleId, UUID.randomUUID(), 0, T0, 1, UUID.randomUUID())));
        assertRejects(
                reserved,
                a -> a.submitPeerScore(
                        new SubmitPeerScore(accountB, battleId, UUID.randomUUID(), 0, T0, 1, accountA, 5)));
        assertRejects(
                reserved,
                a -> a.submitFairnessResponse(new SubmitFairnessResponse(
                        accountA, battleId, UUID.randomUUID(), 0, T0, 1, FairnessVerdict.FAIR)));
        assertRejects(
                reserved, a -> a.discussionReady(new DiscussionReady(accountA, battleId, UUID.randomUUID(), 0, T0, 1)));
        assertRejects(
                reserved, a -> a.nextRoundReady(new NextRoundReady(accountA, battleId, UUID.randomUUID(), 0, T0, 1)));
    }

    @Test
    void prepareRoundsIllegalBeforeCompetitionPathReady() {
        BattleAggregate random = BattleAggregate.createFromAcceptedMatch(
                battleId,
                UUID.randomUUID(),
                "en",
                null, // random — no competition yet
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
        assertRejects(random, a -> a.prepareRounds(tenQuestions(), T0, correlation));
    }

    @Test
    void scoreBeforeAnswerCompleteIsIllegal() {
        BattleAggregate active = activePresented();
        assertRejects(
                active,
                a -> a.submitPeerScore(
                        new SubmitPeerScore(accountB, battleId, UUID.randomUUID(), a.sequence(), T0, 1, accountA, 5)));
    }

    @Test
    void secondSpeakerCannotAnswerFirst() {
        BattleAggregate active = activePresented();
        assertRejects(
                active,
                a -> a.answerStarted(new AnswerStarted(
                        accountB, battleId, UUID.randomUUID(), a.sequence(), T0, 1, UUID.randomUUID())));
    }

    @Test
    void fairnessBeforeRevealIsIllegal() {
        BattleAggregate active = activePresented();
        long seq = active.sequence();
        UUID turn = UUID.randomUUID();
        active.answerStarted(new AnswerStarted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, turn));
        assertRejects(
                active,
                a -> a.submitFairnessResponse(new SubmitFairnessResponse(
                        accountA, battleId, UUID.randomUUID(), a.sequence(), T0, 1, FairnessVerdict.FAIR)));
    }

    @Test
    void discussionReadyBeforeDiscussionIsIllegal() {
        BattleAggregate active = activePresented();
        assertRejects(
                active,
                a -> a.discussionReady(
                        new DiscussionReady(accountA, battleId, UUID.randomUUID(), a.sequence(), T0, 1)));
    }

    @Test
    void nextRoundReadyBeforeReadinessIsIllegal() {
        BattleAggregate active = activePresented();
        assertRejects(
                active,
                a -> a.nextRoundReady(new NextRoundReady(accountA, battleId, UUID.randomUUID(), a.sequence(), T0, 1)));
    }

    @Test
    void answerCompletedWithoutStartIsIllegal() {
        BattleAggregate active = activePresented();
        assertRejects(
                active,
                a -> a.answerCompleted(new AnswerCompleted(
                        accountA, battleId, UUID.randomUUID(), a.sequence(), T0, 1, UUID.randomUUID())));
    }

    @Test
    void castCompetitionVoteIllegalAfterActive() {
        BattleAggregate active = activePresented();
        assertRejects(
                active,
                a -> a.castCompetitionVote(new CastCompetitionVote(
                        accountA, battleId, UUID.randomUUID(), a.sequence(), T0, UUID.randomUUID())));
    }

    @Test
    void connectCommandsIllegalAfterTerminated() {
        BattleAggregate a = create(UUID.randomUUID());
        a.leaveBattle(new com.minduel.battle.domain.BattleCommand.LeaveBattle(
                accountA,
                battleId,
                UUID.randomUUID(),
                a.sequence(),
                T0,
                com.minduel.battle.domain.BattleCommand.LeaveReason.USER_LEFT));
        assertEqualsTerminated(a);
        assertRejects(
                a, x -> x.connectControl(new ConnectControl(accountB, battleId, UUID.randomUUID(), x.sequence(), T0)));
        assertRejects(
                a, x -> x.connectMedia(new ConnectMedia(accountB, battleId, UUID.randomUUID(), x.sequence(), T0)));
        assertRejects(
                a,
                x -> x.answerStarted(new AnswerStarted(
                        accountA, battleId, UUID.randomUUID(), x.sequence(), T0, 1, UUID.randomUUID())));
        assertRejects(
                a,
                x -> x.submitPeerScore(
                        new SubmitPeerScore(accountB, battleId, UUID.randomUUID(), x.sequence(), T0, 1, accountA, 1)));
        assertRejects(
                a,
                x -> x.submitFairnessResponse(new SubmitFairnessResponse(
                        accountA, battleId, UUID.randomUUID(), x.sequence(), T0, 1, FairnessVerdict.FAIR)));
        assertRejects(
                a,
                x -> x.discussionReady(
                        new DiscussionReady(accountA, battleId, UUID.randomUUID(), x.sequence(), T0, 1)));
        assertRejects(
                a,
                x -> x.nextRoundReady(new NextRoundReady(accountA, battleId, UUID.randomUUID(), x.sequence(), T0, 1)));
        assertRejects(
                a,
                x -> x.leaveBattle(new com.minduel.battle.domain.BattleCommand.LeaveBattle(
                        accountB,
                        battleId,
                        UUID.randomUUID(),
                        x.sequence(),
                        T0,
                        com.minduel.battle.domain.BattleCommand.LeaveReason.USER_LEFT)));
    }

    @Test
    void wrongRoundNumberIsIllegal() {
        BattleAggregate active = activePresented();
        assertRejects(
                active,
                a -> a.answerStarted(new AnswerStarted(
                        accountA, battleId, UUID.randomUUID(), a.sequence(), T0, 2, UUID.randomUUID())));
    }

    @Test
    void selfScoreIsIllegal() {
        BattleAggregate active = activePresented();
        long seq = active.sequence();
        UUID turn = UUID.randomUUID();
        active.answerStarted(new AnswerStarted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, turn));
        seq = active.sequence();
        active.answerCompleted(new AnswerCompleted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, turn));
        assertThrows(
                IllegalArgumentException.class,
                () -> active.submitPeerScore(new SubmitPeerScore(
                        accountA, battleId, UUID.randomUUID(), active.sequence(), T0, 1, accountA, 5)));
    }

    @Test
    void mediaBeforeControlPathStillRequiresParticipant() {
        assertRejects(
                reserved, a -> a.connectMedia(new ConnectMedia(UUID.randomUUID(), battleId, UUID.randomUUID(), 0, T0)));
    }

    private static void assertRejects(BattleAggregate aggregate, Consumer<BattleAggregate> action) {
        assertThrows(RuntimeException.class, () -> action.accept(aggregate));
    }

    private static void assertEqualsTerminated(BattleAggregate a) {
        assertTrue(a.state() == BattleState.TERMINATED || a.state().isTerminal());
    }

    private BattleAggregate create(UUID competition) {
        return BattleAggregate.createFromAcceptedMatch(
                battleId,
                UUID.randomUUID(),
                "en",
                competition,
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

    private BattleAggregate activePresented() {
        BattleAggregate a = create(UUID.randomUUID());
        a.connectControl(new ConnectControl(accountA, battleId, UUID.randomUUID(), 0, T0));
        a.connectControl(new ConnectControl(accountB, battleId, UUID.randomUUID(), 0, T0));
        a.connectMedia(new ConnectMedia(accountA, battleId, UUID.randomUUID(), 0, T0));
        a.connectMedia(new ConnectMedia(accountB, battleId, UUID.randomUUID(), 0, T0));
        a.prepareRounds(tenQuestions(), T0, correlation);
        a.pullEvents();
        return a;
    }

    private static List<UUID> tenQuestions() {
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            ids.add(UUID.randomUUID());
        }
        return ids;
    }
}

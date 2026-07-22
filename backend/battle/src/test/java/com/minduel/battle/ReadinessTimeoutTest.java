package com.minduel.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.NextRoundReadinessTimerService;
import com.minduel.battle.application.NextRoundReadinessTimerService.TickResult;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.BattleDeadlineStore;
import com.minduel.battle.application.port.BattleDeadlineStore.DeadlineRecord;
import com.minduel.battle.application.port.TimeoutCommandQueue;
import com.minduel.battle.application.port.TimeoutCommandQueue.TimeoutCommand;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.AnswerCompleted;
import com.minduel.battle.domain.BattleCommand.AnswerStarted;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleCommand.DiscussionReady;
import com.minduel.battle.domain.BattleCommand.FairnessVerdict;
import com.minduel.battle.domain.BattleCommand.SubmitFairnessResponse;
import com.minduel.battle.domain.BattleCommand.SubmitPeerScore;
import com.minduel.battle.domain.RoundState;
import com.minduel.common.time.FixedTimeProvider;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Readiness timeout: reminder then unresponsive handling with no strike (ticket 1276 / BR-046).
 */
final class ReadinessTimeoutTest {
    private static final Instant T0 = Instant.parse("2026-07-22T15:00:00Z");

    private FixedTimeProvider clock;
    private InMemoryAggregates aggregates;
    private NextRoundReadinessTimerService timer;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;

    @BeforeEach
    void setUp() {
        clock = FixedTimeProvider.at(T0);
        aggregates = new InMemoryAggregates();
        timer = NextRoundReadinessTimerService.createForTests(
                clock, aggregates, new InMemoryDeadlines(), new InMemoryQueue());
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        aggregates.put(activeInReadiness());
    }

    @Test
    void reminderThenUnresponsiveWithNoStrike() {
        var opened = timer.openLease(battleId, 1, T0);
        assertEquals(T0.plusSeconds(45), opened.reminderAt());
        assertEquals(T0.plusSeconds(60), opened.deadline());

        clock.set(T0.plusSeconds(44));
        TickResult before = timer.tick(battleId, 1);
        assertFalse(before.reminderDue());
        assertFalse(before.hardDue());
        assertFalse(before.strikeCreated());
        assertEquals(0, before.timeoutTransitions());

        clock.set(T0.plusSeconds(45));
        TickResult remind = timer.tick(battleId, 1);
        assertTrue(remind.reminded());
        assertTrue(remind.reminderDue());
        assertFalse(remind.hardDue());
        assertFalse(remind.unresponsiveApplied());
        assertFalse(remind.strikeCreated());
        assertEquals(0, remind.timeoutTransitions());
        assertTrue(remind.detail().toLowerCase().contains("remind")
                || remind.detail().toLowerCase().contains("unresponsive"));

        clock.set(T0.plusSeconds(60));
        TickResult hard = timer.tick(battleId, 1);
        assertTrue(hard.unresponsiveApplied());
        assertFalse(hard.strikeCreated());
        assertEquals(1, hard.timeoutTransitions());

        clock.set(T0.plusSeconds(90));
        TickResult after = timer.tick(battleId, 1);
        assertEquals(1, after.timeoutTransitions());
        assertFalse(after.strikeCreated());
        assertTrue(after.unresponsiveApplied());
    }

    @Test
    void bothReadySkipsUnresponsiveAndStrike() {
        timer.openLease(battleId, 1, T0);
        timer.markBothReady(battleId, 1);
        clock.set(T0.plusSeconds(60));
        TickResult result = timer.tick(battleId, 1);
        assertFalse(result.unresponsiveApplied());
        assertFalse(result.strikeCreated());
        assertEquals(0, result.timeoutTransitions());
    }

    private BattleAggregate activeInReadiness() {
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
        long seq = agg.sequence();
        UUID t1 = UUID.randomUUID();
        agg.answerStarted(new AnswerStarted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, t1));
        seq = agg.sequence();
        agg.answerCompleted(new AnswerCompleted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, t1));
        seq = agg.sequence();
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
        seq = agg.sequence();
        agg.submitFairnessResponse(new SubmitFairnessResponse(
                accountA, battleId, UUID.randomUUID(), seq, T0, 1, FairnessVerdict.FAIR));
        seq = agg.sequence();
        agg.submitFairnessResponse(new SubmitFairnessResponse(
                accountB, battleId, UUID.randomUUID(), seq, T0, 1, FairnessVerdict.FAIR));
        seq = agg.sequence();
        agg.discussionReady(new DiscussionReady(
                accountA, battleId, UUID.randomUUID(), seq, T0, 1));
        agg.pullEvents();
        assertEquals(RoundState.READINESS, agg.currentRoundRuntime().orElseThrow().roundState());
        return agg;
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
        public void cancel(UUID battleId, com.minduel.battle.application.BattleTimeoutKind kind, int roundNumber) {}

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
}

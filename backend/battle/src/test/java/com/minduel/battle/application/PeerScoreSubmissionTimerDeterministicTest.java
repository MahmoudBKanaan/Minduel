package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.PeerScoreSubmissionTimerService.TickResult;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.BattleDeadlineStore;
import com.minduel.battle.application.port.BattleDeadlineStore.DeadlineRecord;
import com.minduel.battle.application.port.TimeoutCommandQueue;
import com.minduel.battle.application.port.TimeoutCommandQueue.TimeoutCommand;
import com.minduel.battle.config.BattleTimerConfiguration;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.AnswerCompleted;
import com.minduel.battle.domain.BattleCommand.AnswerStarted;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleState;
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
 * Deterministic peer-score timer test (ticket 1258): advance {@link FixedTimeProvider} before, at
 * and after deadline; verify exactly one timeout transition and rule {@code remind for 15 additional
 * seconds; then unresponsive handling without fabricated score}.
 */
final class PeerScoreSubmissionTimerDeterministicTest {
    private static final Instant T0 = Instant.parse("2026-07-21T21:00:00Z");

    private FixedTimeProvider clock;
    private InMemoryAggregates aggregates;
    private InMemoryDeadlines deadlines;
    private InMemoryQueue queue;
    private PeerScoreSubmissionTimerService service;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;

    @BeforeEach
    void setUp() {
        clock = FixedTimeProvider.at(T0);
        aggregates = new InMemoryAggregates();
        deadlines = new InMemoryDeadlines();
        queue = new InMemoryQueue();
        service = PeerScoreSubmissionTimerService.createForTests(clock, aggregates, deadlines, queue);
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        aggregates.put(activeInFirstScore());
    }

    @Test
    void advancesBeforeRemindHardAndAfter_exactlyOneUnresponsiveWithoutFabricatedScore() {
        assertEquals(30, service.peerScoreSubmissionSeconds());
        assertEquals(15, service.peerScoreReminderSeconds());
        assertEquals(30, BattleTimerConfiguration.PEER_SCORE_SUBMISSION_SECONDS);

        // B is scorer for first speaker A
        var opened = service.openLease(battleId, 1, accountB, T0);
        assertEquals(T0.plusSeconds(30), opened.softDeadline());
        assertEquals(T0.plusSeconds(45), opened.hardDeadline());

        // BEFORE soft
        clock.set(T0.plusSeconds(29));
        TickResult before = service.tick(battleId, 1);
        assertFalse(before.softDue());
        assertFalse(before.hardDue());
        assertFalse(before.reminded());
        assertEquals(0, before.timeoutTransitions());

        // AT soft (30s) — reminder window starts
        clock.set(T0.plusSeconds(30));
        TickResult remind = service.tick(battleId, 1);
        assertTrue(remind.softDue());
        assertFalse(remind.hardDue());
        assertTrue(remind.reminded());
        assertTrue(remind.remindedThisTick() || remind.detail().contains("remind"));
        assertEquals(0, remind.timeoutTransitions());
        assertFalse(remind.unresponsiveApplied());
        assertFalse(remind.fabricatedScore());

        // DURING reminder (before hard)
        clock.set(T0.plusSeconds(44));
        TickResult during = service.tick(battleId, 1);
        assertTrue(during.softDue());
        assertFalse(during.hardDue());
        assertTrue(during.reminded());
        assertEquals(0, during.timeoutTransitions());

        // Snapshot locked scores before hard timeout
        Map<UUID, Integer> scoresBefore = aggregates
                .findById(battleId)
                .orElseThrow()
                .currentRoundRuntime()
                .orElseThrow()
                .lockedScores();
        assertFalse(scoresBefore.containsKey(accountB));

        // AT hard (45s) — exactly one unresponsive transition, no fabricated score
        clock.set(T0.plusSeconds(45));
        TickResult hard = service.tick(battleId, 1);
        assertTrue(hard.hardDue());
        assertTrue(hard.unresponsiveApplied());
        assertFalse(hard.fabricatedScore());
        assertEquals(1, hard.timeoutTransitions());
        assertTrue(hard.detail().contains("without fabricated score")
                || hard.detail().contains("unresponsive"));
        assertEquals(
                BattleState.TERMINATED,
                aggregates.findById(battleId).orElseThrow().state());

        // AFTER — still exactly one
        clock.set(T0.plusSeconds(90));
        TickResult after = service.tick(battleId, 1);
        assertTrue(after.unresponsiveApplied());
        assertFalse(after.fabricatedScore());
        assertEquals(1, after.timeoutTransitions());
        assertEquals(1, queue.commands.size());
    }

    @Test
    void scoreSubmittedSkipsUnresponsive() {
        service.openLease(battleId, 1, accountB, T0);
        service.markScoreSubmitted(battleId, 1);
        clock.set(T0.plusSeconds(45));
        TickResult result = service.tick(battleId, 1);
        assertFalse(result.unresponsiveApplied());
        assertEquals(0, result.timeoutTransitions());
        assertEquals(
                BattleState.ACTIVE, aggregates.findById(battleId).orElseThrow().state());
    }

    private BattleAggregate activeInFirstScore() {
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
        UUID turn = UUID.randomUUID();
        agg.answerStarted(new AnswerStarted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, turn));
        seq = agg.sequence();
        agg.answerCompleted(new AnswerCompleted(accountA, battleId, UUID.randomUUID(), seq, T0, 1, turn));
        agg.pullEvents();
        assertEquals(
                RoundState.FIRST_SCORE, agg.currentRoundRuntime().orElseThrow().roundState());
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
        public void cancel(UUID battleId, BattleTimeoutKind kind, int roundNumber) {}

        @Override
        public void markEnqueued(UUID deadlineId) {}
    }

    private static final class InMemoryQueue implements TimeoutCommandQueue {
        final List<TimeoutCommand> commands = new ArrayList<>();
        private final Set<String> keys = ConcurrentHashMap.newKeySet();

        @Override
        public boolean enqueueIdempotent(TimeoutCommand command) {
            if (!keys.add(command.idempotencyKey())) {
                return false;
            }
            commands.add(command);
            return true;
        }
    }
}

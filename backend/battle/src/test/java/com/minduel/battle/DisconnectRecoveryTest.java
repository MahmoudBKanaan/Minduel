package com.minduel.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.ActorContext;
import com.minduel.battle.application.BattleRecoveryUseCase;
import com.minduel.battle.application.BattleRecoveryUseCase.RecoveryCommand;
import com.minduel.battle.application.BattleRecoveryUseCase.RecoveryResult;
import com.minduel.battle.application.DisconnectGraceTimerService;
import com.minduel.battle.application.DisconnectGraceTimerService.TickResult;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.BattleDeadlineStore;
import com.minduel.battle.application.port.BattleDeadlineStore.DeadlineRecord;
import com.minduel.battle.application.port.TimeoutCommandQueue;
import com.minduel.battle.application.port.TimeoutCommandQueue.TimeoutCommand;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleCommand.Heartbeat;
import com.minduel.battle.domain.BattleState;
import com.minduel.battle.domain.BattleStateEvent;
import com.minduel.battle.domain.BattleStateEventRepository;
import com.minduel.common.time.FixedTimeProvider;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Disconnect recovery: reconnect within 60s grace and grace expiry (ticket 1277 / KB §14.2).
 */
final class DisconnectRecoveryTest {
    private static final Instant T0 = Instant.parse("2026-07-22T15:30:00Z");

    private FixedTimeProvider clock;
    private InMemoryAggregates aggregates;
    private InMemoryEvents events;
    private DisconnectGraceTimerService graceTimer;
    private BattleRecoveryUseCase recovery;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;

    @BeforeEach
    void setUp() {
        clock = FixedTimeProvider.at(T0);
        aggregates = new InMemoryAggregates();
        events = new InMemoryEvents();
        graceTimer = DisconnectGraceTimerService.createForTests(
                clock, aggregates, new InMemoryDeadlines(), new InMemoryQueue());
        recovery = new BattleRecoveryUseCase(aggregates, events, Clock.fixed(T0, ZoneOffset.UTC));
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        BattleAggregate agg = activeBattle();
        aggregates.put(agg);
        events.append(new BattleStateEvent(
                UUID.randomUUID(),
                battleId,
                1,
                "BATTLE_CREATED",
                "{\"eventType\":\"BATTLE_CREATED\"}",
                T0,
                UUID.randomUUID()));
        events.append(new BattleStateEvent(
                UUID.randomUUID(),
                battleId,
                2,
                "ROUND_STARTED",
                "{\"eventType\":\"ROUND_STARTED\"}",
                T0.plusSeconds(1),
                UUID.randomUUID()));
    }

    @Test
    void reconnectWithinSixtySecondsRetainsStateAndAllowsReplay() {
        long seqAtDisconnect = aggregates.findById(battleId).orElseThrow().sequence();
        graceTimer.openLease(battleId, accountA, T0);

        // Within grace
        clock.set(T0.plusSeconds(30));
        TickResult mid = graceTimer.tick(battleId, accountA);
        assertFalse(mid.due());
        assertTrue(mid.reconnectPermitted());
        assertTrue(mid.replayPermitted());
        assertTrue(mid.stateRetained());
        assertEquals(0, mid.timeoutTransitions());

        // Reconnect + recovery snapshot/replay
        graceTimer.markReconnected(battleId, accountA);
        RecoveryResult recovered = recovery.recover(new RecoveryCommand(battleId, 0L, false), actor(accountA));
        assertEquals(accountA, recovered.snapshot().self().accountId());
        assertFalse(recovered.replayEvents().isEmpty());
        assertTrue(recovered.authoritativeSequence() >= seqAtDisconnect);

        // Optional heartbeat clear path when recovering
        BattleAggregate agg = aggregates.findById(battleId).orElseThrow();
        if (agg.state() != BattleState.RECOVERING) {
            agg.enterRecovery(T0.plusSeconds(30), UUID.randomUUID());
            aggregates.save(agg);
        }
        agg = aggregates.findById(battleId).orElseThrow();
        agg.heartbeat(new Heartbeat(
                accountA, battleId, UUID.randomUUID(), agg.sequence(), T0.plusSeconds(31), (int) agg.sequence()));
        aggregates.save(agg);

        clock.set(T0.plusSeconds(60));
        TickResult atGrace = graceTimer.tick(battleId, accountA);
        // Already reconnected — no forfeit transition required
        assertTrue(atGrace.reconnectPermitted());
        assertTrue(atGrace.stateRetained());
        assertTrue(atGrace.replayPermitted());
    }

    @Test
    void graceExpiryAppliesOnceAndStillPermitsReconnectReplayPolicy() {
        BattleAggregate before = aggregates.findById(battleId).orElseThrow();
        long seqBefore = before.sequence();
        BattleState stateBefore = before.state();
        assertEquals(BattleState.ACTIVE, stateBefore);

        graceTimer.openLease(battleId, accountA, T0);

        clock.set(T0.plusSeconds(59));
        assertFalse(graceTimer.tick(battleId, accountA).graceApplied());

        clock.set(T0.plusSeconds(60));
        TickResult expired = graceTimer.tick(battleId, accountA);
        assertTrue(expired.due());
        assertTrue(expired.graceApplied());
        assertEquals(1, expired.timeoutTransitions());
        assertTrue(expired.stateRetained());
        assertTrue(expired.reconnectPermitted());
        assertTrue(expired.replayPermitted());
        assertEquals(
                BattleState.RECOVERING,
                aggregates.findById(battleId).orElseThrow().state());
        assertTrue(aggregates.findById(battleId).orElseThrow().sequence() >= seqBefore);

        // After grace expiry, recovery still returns snapshot + replay window
        RecoveryResult recovered = recovery.recover(new RecoveryCommand(battleId, 1L, false), actor(accountA));
        assertEquals(1, recovered.replayEvents().size());
        assertEquals(2L, recovered.replayEvents().get(0).sequence());

        clock.set(T0.plusSeconds(120));
        TickResult after = graceTimer.tick(battleId, accountA);
        assertEquals(1, after.timeoutTransitions());
        assertTrue(after.stateRetained());
        assertTrue(after.reconnectPermitted());
        assertTrue(after.replayPermitted());
    }

    private BattleAggregate activeBattle() {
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
        agg.pullEvents();
        return agg;
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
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

    private static final class InMemoryEvents implements BattleStateEventRepository {
        private final List<BattleStateEvent> all = new ArrayList<>();

        @Override
        public BattleStateEvent append(BattleStateEvent event) {
            all.add(event);
            return event;
        }

        @Override
        public Optional<BattleStateEvent> findByBattleAndSequence(UUID battleId, long sequence) {
            return all.stream()
                    .filter(e -> e.battleId().equals(battleId) && e.sequence() == sequence)
                    .findFirst();
        }

        @Override
        public List<BattleStateEvent> replayAfter(UUID battleId, long sequenceExclusive) {
            return all.stream()
                    .filter(e -> e.battleId().equals(battleId) && e.sequence() > sequenceExclusive)
                    .sorted(Comparator.comparingLong(BattleStateEvent::sequence))
                    .toList();
        }

        @Override
        public List<BattleStateEvent> findByCorrelationId(UUID correlationId) {
            return all.stream()
                    .filter(e -> e.correlationId().equals(correlationId))
                    .toList();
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

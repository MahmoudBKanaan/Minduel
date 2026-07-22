package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.DisconnectGraceTimerService.TickResult;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.BattleDeadlineStore;
import com.minduel.battle.application.port.BattleDeadlineStore.DeadlineRecord;
import com.minduel.battle.application.port.TimeoutCommandQueue;
import com.minduel.battle.application.port.TimeoutCommandQueue.TimeoutCommand;
import com.minduel.battle.config.BattleTimerConfiguration;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleState;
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
 * Deterministic disconnect grace timer test (ticket 1266): advance {@link FixedTimeProvider} before,
 * at and after deadline; verify exactly one timeout transition and rule {@code retain state and
 * permit reconnect/replay}.
 */
final class DisconnectGraceTimerDeterministicTest {
    private static final Instant T0 = Instant.parse("2026-07-21T23:00:00Z");

    private FixedTimeProvider clock;
    private InMemoryAggregates aggregates;
    private InMemoryDeadlines deadlines;
    private InMemoryQueue queue;
    private DisconnectGraceTimerService service;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;

    @BeforeEach
    void setUp() {
        clock = FixedTimeProvider.at(T0);
        aggregates = new InMemoryAggregates();
        deadlines = new InMemoryDeadlines();
        queue = new InMemoryQueue();
        service = DisconnectGraceTimerService.createForTests(clock, aggregates, deadlines, queue);
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        aggregates.put(activeBattle());
    }

    @Test
    void advancesBeforeAtAndAfterDeadline_exactlyOneTimeout_retainStatePermitReconnectReplay() {
        assertEquals(60, service.disconnectGraceSeconds());
        assertEquals(60, BattleTimerConfiguration.DISCONNECT_GRACE_SECONDS);

        BattleAggregate beforeOpen = aggregates.findById(battleId).orElseThrow();
        long seqBefore = beforeOpen.sequence();
        BattleState stateBefore = beforeOpen.state();

        var opened = service.openLease(battleId, accountA, T0);
        Instant deadline = opened.deadline();
        assertEquals(T0.plusSeconds(60), deadline);

        // BEFORE — grace window; retain + reconnect/replay permitted
        clock.set(T0.plusSeconds(59));
        TickResult before = service.tick(battleId, accountA);
        assertFalse(before.due());
        assertFalse(before.graceApplied());
        assertTrue(before.stateRetained());
        assertTrue(before.reconnectPermitted());
        assertTrue(before.replayPermitted());
        assertEquals(0, before.timeoutTransitions());
        assertEquals(stateBefore, aggregates.findById(battleId).orElseThrow().state());
        assertEquals(seqBefore, aggregates.findById(battleId).orElseThrow().sequence());

        // AT deadline — exactly one timeout; recovery retains authoritative state for reconnect/replay
        clock.set(deadline);
        TickResult at = service.tick(battleId, accountA);
        assertTrue(at.due());
        assertTrue(at.graceApplied());
        assertTrue(at.stateRetained());
        assertTrue(at.reconnectPermitted());
        assertTrue(at.replayPermitted());
        assertEquals(1, at.timeoutTransitions());
        assertTrue(at.detail().toLowerCase().contains("reconnect")
                || at.detail().toLowerCase().contains("replay")
                || at.detail().toLowerCase().contains("retain"));
        assertEquals(
                BattleState.RECOVERING,
                aggregates.findById(battleId).orElseThrow().state());
        // Sequence remains authoritative (not wiped)
        assertTrue(aggregates.findById(battleId).orElseThrow().sequence() >= seqBefore);

        // AFTER — still exactly one transition; reconnect/replay still permitted
        clock.set(deadline.plusSeconds(30));
        TickResult after = service.tick(battleId, accountA);
        assertTrue(after.due());
        assertTrue(after.graceApplied());
        assertTrue(after.stateRetained());
        assertTrue(after.reconnectPermitted());
        assertTrue(after.replayPermitted());
        assertEquals(1, after.timeoutTransitions());
        assertEquals(1, queue.commands.size());
        assertEquals(
                BattleState.RECOVERING,
                aggregates.findById(battleId).orElseThrow().state());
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
        assertEquals(BattleState.ACTIVE, agg.state());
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

package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.AudioConnectionTimerService.TickResult;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.BattleDeadlineStore;
import com.minduel.battle.application.port.BattleDeadlineStore.DeadlineRecord;
import com.minduel.battle.application.port.TimeoutCommandQueue;
import com.minduel.battle.application.port.TimeoutCommandQueue.TimeoutCommand;
import com.minduel.battle.config.BattleTimerConfiguration;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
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
 * Deterministic audio-connection timer test (ticket 1254): advance {@link FixedTimeProvider} before,
 * at and after deadline; verify exactly one timeout transition and rule {@code show recovery state
 * and retry within match/battle policy}.
 */
final class AudioConnectionTimerDeterministicTest {
    private static final Instant T0 = Instant.parse("2026-07-21T20:00:00Z");

    private FixedTimeProvider clock;
    private InMemoryAggregates aggregates;
    private InMemoryDeadlines deadlines;
    private InMemoryQueue queue;
    private AudioConnectionTimerService service;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;

    @BeforeEach
    void setUp() {
        clock = FixedTimeProvider.at(T0);
        aggregates = new InMemoryAggregates();
        deadlines = new InMemoryDeadlines();
        queue = new InMemoryQueue();
        service = AudioConnectionTimerService.createForTests(clock, aggregates, deadlines, queue);
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        aggregates.put(createConnectingControlBattle());
    }

    @Test
    void advancesBeforeAtAndAfterDeadline_exactlyOneRecoveryTransition() {
        assertEquals(15, service.audioConnectionSeconds());
        assertEquals(15, BattleTimerConfiguration.AUDIO_CONNECTION_SECONDS);

        var opened = service.openLease(battleId, T0);
        Instant deadline = opened.deadline();
        assertEquals(T0.plusSeconds(15), deadline);
        assertTrue(deadlines.findByIdempotencyKey(opened.idempotencyKey()).isPresent());

        // BEFORE — no recovery
        clock.set(T0.plusSeconds(14));
        TickResult before = service.tick(battleId);
        assertFalse(before.due());
        assertFalse(before.recoveryShown());
        assertEquals(0, before.timeoutTransitions());
        assertEquals(
                BattleState.CONNECTING_CONTROL,
                aggregates.findById(battleId).orElseThrow().state());

        // AT deadline — exactly one timeout → recovery UI, retry allowed
        clock.set(deadline);
        TickResult at = service.tick(battleId);
        assertTrue(at.due());
        assertTrue(at.recoveryShown());
        assertTrue(at.retryAllowed());
        assertEquals(1, at.timeoutTransitions());
        assertTrue(at.detail().toLowerCase().contains("recovery"));
        assertEquals(
                BattleState.RECOVERING,
                aggregates.findById(battleId).orElseThrow().state());
        assertEquals(BattleState.RECOVERING, at.stateAfter());

        // AFTER — still exactly one transition; retry remains within policy
        clock.set(deadline.plusSeconds(45));
        TickResult after = service.tick(battleId);
        assertTrue(after.due());
        assertTrue(after.recoveryShown());
        assertTrue(after.retryAllowed());
        assertEquals(1, after.timeoutTransitions());
        assertEquals(1, queue.commands.size());
        assertEquals(
                BattleState.RECOVERING,
                aggregates.findById(battleId).orElseThrow().state());
    }

    @Test
    void mediaReadySkipsRecoveryAfterDeadline() {
        service.openLease(battleId, T0);
        service.markMediaReady(battleId);
        clock.set(T0.plusSeconds(15));
        TickResult at = service.tick(battleId);
        assertTrue(at.due());
        assertFalse(at.recoveryShown());
        assertEquals(0, at.timeoutTransitions());
        assertEquals(
                BattleState.CONNECTING_CONTROL,
                aggregates.findById(battleId).orElseThrow().state());
    }

    private BattleAggregate createConnectingControlBattle() {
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
        // RESERVED → CONNECTING_CONTROL so MEDIA timeout can enter RECOVERING
        agg.connectControl(new ConnectControl(accountA, battleId, UUID.randomUUID(), 0, T0));
        agg.pullEvents();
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

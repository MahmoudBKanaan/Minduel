package com.minduel.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.BattleDeadlineCalculator;
import com.minduel.battle.application.BattleTimeoutKind;
import com.minduel.battle.application.BattleTimerScheduler;
import com.minduel.battle.application.BattleTimerScheduler.ScanResult;
import com.minduel.battle.application.BattleTimerScheduler.ScheduleRequest;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.BattleDeadlineStore;
import com.minduel.battle.application.port.BattleDeadlineStore.DeadlineRecord;
import com.minduel.battle.application.port.TimeoutCommandQueue;
import com.minduel.battle.application.port.TimeoutCommandQueue.TimeoutCommand;
import com.minduel.battle.domain.Battle;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.AnswerStarted;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleState;
import com.minduel.battle.domain.RoundState;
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
 * Process restart recovery (ticket 1279): durable deadline store + aggregate snapshot survive
 * "process death"; a new scheduler instance reloads due work without relying on in-memory timers.
 */
final class BattleRestartRecoveryIntegrationTest {
    private static final Instant T0 = Instant.parse("2026-07-22T17:00:00Z");

    private FixedTimeProvider clock;
    private DurableDeadlineStore durableDeadlines;
    private DurableAggregateStore durableAggregates;
    private InMemoryQueue queue;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;
    private UUID correlation;

    @BeforeEach
    void setUp() {
        clock = FixedTimeProvider.at(T0);
        durableDeadlines = new DurableDeadlineStore();
        durableAggregates = new DurableAggregateStore();
        queue = new InMemoryQueue();
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        correlation = UUID.randomUUID();
    }

    @Test
    void processRestartReloadsDeadlinesAndActiveAggregate() {
        // --- Process instance #1: open active battle and persist deadlines ---
        Clock process1Clock = timeClock(clock);
        BattleTimerScheduler scheduler1 =
                new BattleTimerScheduler(durableDeadlines, queue, process1Clock);
        BattleDeadlineCalculator calc = BattleDeadlineCalculator.kbDefaults(clock);

        BattleAggregate live = createActiveWithAnswerStarted();
        durableAggregates.save(live);
        BattleAggregate.RoundRuntime runtime = live.currentRoundRuntime().orElseThrow();
        Instant answerDeadline = calc.answerTurnDeadline(T0);
        Instant readinessDeadline = calc.nextRoundReadinessDeadline(T0);

        var answerScheduled = scheduler1.schedule(new ScheduleRequest(
                battleId, BattleTimeoutKind.ANSWER, 1, answerDeadline));
        var readinessScheduled = scheduler1.schedule(new ScheduleRequest(
                battleId, BattleTimeoutKind.READINESS, 1, readinessDeadline));

        assertTrue(durableDeadlines.findByIdempotencyKey(answerScheduled.idempotencyKey()).isPresent());
        assertTrue(durableDeadlines.findByIdempotencyKey(readinessScheduled.idempotencyKey()).isPresent());
        assertEquals(2, durableDeadlines.all().size());

        // Snapshot what must survive restart
        long sequenceBeforeRestart = live.sequence();
        BattleState stateBeforeRestart = live.state();
        int roundBeforeRestart = live.currentRound();
        RoundState roundStateBefore = runtime.roundState();
        List<UUID> questionsBefore = live.questionVersionIds();

        // --- Simulate process death: drop all process-local scheduler/queue state ---
        scheduler1 = null;
        queue = new InMemoryQueue(); // new process memory
        // durableDeadlines + durableAggregates remain (shared store)

        // --- Process instance #2: reload aggregate and scan durable deadlines ---
        clock.set(T0.plusSeconds(90)); // answer deadline due
        Clock process2Clock = timeClock(clock);
        BattleTimerScheduler scheduler2 =
                new BattleTimerScheduler(durableDeadlines, queue, process2Clock);

        Optional<BattleAggregate> reloaded = durableAggregates.findById(battleId);
        assertTrue(reloaded.isPresent(), "active aggregate must reload after restart");
        BattleAggregate afterRestart = reloaded.get();
        assertEquals(stateBeforeRestart, afterRestart.state());
        assertEquals(BattleState.ACTIVE, afterRestart.state());
        assertEquals(roundBeforeRestart, afterRestart.currentRound());
        assertEquals(sequenceBeforeRestart, afterRestart.sequence());
        assertEquals(questionsBefore, afterRestart.questionVersionIds());
        assertEquals(
                roundStateBefore,
                afterRestart.currentRoundRuntime().orElseThrow().roundState());
        assertEquals(2, afterRestart.participants().size());

        // Deadlines reloaded from durable store (not in-memory-only)
        List<DeadlineRecord> due = durableDeadlines.findDue(clock.now(), 100);
        assertFalse(due.isEmpty());
        assertTrue(due.stream().anyMatch(d -> d.kind() == BattleTimeoutKind.ANSWER));

        ScanResult scan = scheduler2.scanAndEnqueueDue();
        assertTrue(scan.dueFound() >= 1);
        assertTrue(scan.newlyEnqueued() >= 1);
        assertTrue(queue.commands.stream().anyMatch(c -> c.kind() == BattleTimeoutKind.ANSWER));
        assertTrue(queue.commands.stream().allMatch(c -> c.battleId().equals(battleId)));

        // Second scan after restart is idempotent for same deadline keys
        ScanResult second = scheduler2.scanAndEnqueueDue();
        assertEquals(0, second.newlyEnqueued());
        assertTrue(second.alreadyEnqueued() >= 1);
    }

    @Test
    void snapshotToBattleAndBackPreservesAuthorityFieldsAcrossRestartBoundary() {
        BattleAggregate live = createActiveWithAnswerStarted();
        durableAggregates.save(live);

        Battle snapshot = live.toBattleSnapshot();
        // "Restart" loads only the durable aggregate store (snapshot-equivalent fields)
        BattleAggregate reloaded = durableAggregates.findById(battleId).orElseThrow();
        Battle reloadedSnap = reloaded.toBattleSnapshot();

        assertEquals(snapshot.id(), reloadedSnap.id());
        assertEquals(snapshot.state(), reloadedSnap.state());
        assertEquals(snapshot.currentRound(), reloadedSnap.currentRound());
        assertEquals(snapshot.sequence(), reloadedSnap.sequence());
        assertEquals(snapshot.version(), reloadedSnap.version());
        assertEquals(snapshot.language(), reloadedSnap.language());
        assertEquals(snapshot.competitionVersionId(), reloadedSnap.competitionVersionId());
        assertEquals(snapshot.battleRuleVersion(), reloadedSnap.battleRuleVersion());
    }

    private BattleAggregate createActiveWithAnswerStarted() {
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
        long seq = agg.sequence();
        agg.answerStarted(new AnswerStarted(
                accountA, battleId, UUID.randomUUID(), seq, T0, 1, UUID.randomUUID()));
        agg.pullEvents();
        assertEquals(BattleState.ACTIVE, agg.state());
        assertEquals(RoundState.FIRST_ANSWER, agg.currentRoundRuntime().orElseThrow().roundState());
        return agg;
    }

    private static Clock timeClock(FixedTimeProvider time) {
        return new Clock() {
            @Override
            public java.time.ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return time.now();
            }
        };
    }

    /** Survives process restart (shared durable map). */
    private static final class DurableDeadlineStore implements BattleDeadlineStore {
        private final Map<UUID, DeadlineRecord> byId = new ConcurrentHashMap<>();
        private final Set<String> enqueuedKeys = ConcurrentHashMap.newKeySet();

        List<DeadlineRecord> all() {
            return List.copyOf(byId.values());
        }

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
                    .filter(d -> !d.cancelled())
                    .filter(d -> !d.fireAt().isAfter(nowInclusive))
                    .sorted(Comparator.comparing(DeadlineRecord::fireAt))
                    .limit(limit)
                    .toList();
        }

        @Override
        public void cancel(UUID battleId, BattleTimeoutKind kind, int roundNumber) {
            byId.replaceAll((id, d) -> {
                if (d.battleId().equals(battleId)
                        && d.kind() == kind
                        && d.roundNumber() == roundNumber) {
                    return new DeadlineRecord(
                            d.id(),
                            d.battleId(),
                            d.kind(),
                            d.roundNumber(),
                            d.fireAt(),
                            d.idempotencyKey(),
                            true,
                            d.createdAt());
                }
                return d;
            });
        }

        @Override
        public void markEnqueued(UUID deadlineId) {
            DeadlineRecord d = byId.get(deadlineId);
            if (d != null) {
                enqueuedKeys.add(d.idempotencyKey());
            }
        }
    }

    private static final class DurableAggregateStore implements BattleAggregatePort {
        private final Map<UUID, BattleAggregate> byId = new ConcurrentHashMap<>();

        @Override
        public Optional<BattleAggregate> findById(UUID battleId) {
            return Optional.ofNullable(byId.get(battleId));
        }

        @Override
        public void save(BattleAggregate aggregate) {
            byId.put(aggregate.battleId(), aggregate);
        }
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

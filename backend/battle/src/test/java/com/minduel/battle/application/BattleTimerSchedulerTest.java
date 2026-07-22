package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.BattleTimerScheduler.ScheduleRequest;
import com.minduel.battle.application.BattleTimerScheduler.ScanResult;
import com.minduel.battle.application.port.BattleDeadlineStore;
import com.minduel.battle.application.port.BattleDeadlineStore.DeadlineRecord;
import com.minduel.battle.application.port.TimeoutCommandQueue;
import com.minduel.battle.application.port.TimeoutCommandQueue.TimeoutCommand;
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

final class BattleTimerSchedulerTest {
    private static final Instant NOW = Instant.parse("2026-07-21T19:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryDeadlines deadlines;
    private InMemoryQueue queue;
    private BattleTimerScheduler scheduler;

    @BeforeEach
    void setUp() {
        deadlines = new InMemoryDeadlines();
        queue = new InMemoryQueue();
        scheduler = new BattleTimerScheduler(deadlines, queue, CLOCK);
    }

    @Test
    void schedulePersistsDeadlineNotOnlyInMemory() {
        UUID battleId = UUID.randomUUID();
        Instant fireAt = NOW.plusSeconds(90);
        var result = scheduler.schedule(new ScheduleRequest(battleId, BattleTimeoutKind.ANSWER, 1, fireAt));

        assertTrue(deadlines.findByIdempotencyKey(result.idempotencyKey()).isPresent());
        DeadlineRecord stored = deadlines.findByIdempotencyKey(result.idempotencyKey()).orElseThrow();
        assertEquals(battleId, stored.battleId());
        assertEquals(BattleTimeoutKind.ANSWER, stored.kind());
        assertEquals(fireAt, stored.fireAt());
        assertFalse(stored.cancelled());
    }

    @Test
    void scanEnqueuesIdempotentTimeoutCommands() {
        UUID battleId = UUID.randomUUID();
        Instant past = NOW.minusSeconds(1);
        scheduler.schedule(new ScheduleRequest(battleId, BattleTimeoutKind.SCORE, 1, past));
        scheduler.schedule(new ScheduleRequest(battleId, BattleTimeoutKind.READINESS, 1, past));

        ScanResult first = scheduler.scanAndEnqueueDue();
        assertEquals(2, first.dueFound());
        assertEquals(2, first.newlyEnqueued());
        assertEquals(0, first.alreadyEnqueued());
        assertEquals(2, queue.commands.size());

        // Second scan: same deadlines still due but enqueue is idempotent
        ScanResult second = scheduler.scanAndEnqueueDue();
        assertEquals(2, second.alreadyEnqueued());
        assertEquals(0, second.newlyEnqueued());
        assertEquals(2, queue.commands.size());
    }

    @Test
    void cancelPreventsEnqueue() {
        UUID battleId = UUID.randomUUID();
        Instant past = NOW.minusSeconds(5);
        scheduler.schedule(new ScheduleRequest(battleId, BattleTimeoutKind.DISCUSSION, 2, past));
        scheduler.cancel(battleId, BattleTimeoutKind.DISCUSSION, 2);

        ScanResult scan = scheduler.scanAndEnqueueDue();
        assertEquals(0, scan.newlyEnqueued());
        assertTrue(queue.commands.isEmpty());
    }

    private static final class InMemoryDeadlines implements BattleDeadlineStore {
        private final Map<UUID, DeadlineRecord> byId = new ConcurrentHashMap<>();
        private final Set<UUID> enqueued = ConcurrentHashMap.newKeySet();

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
            enqueued.add(deadlineId);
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

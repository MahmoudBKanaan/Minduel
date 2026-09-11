package com.minduel.battle.application;

import com.minduel.battle.application.port.BattleDeadlineStore;
import com.minduel.battle.application.port.BattleDeadlineStore.DeadlineRecord;
import com.minduel.battle.application.port.TimeoutCommandQueue;
import com.minduel.battle.application.port.TimeoutCommandQueue.TimeoutCommand;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;

/**
 * Schedules <b>persisted</b> battle deadlines and enqueues idempotent timeout commands (KB §14.2).
 *
 * <p>Does not rely on process-local in-memory timers as the sole source of truth — deadlines are
 * upserted into {@link BattleDeadlineStore} and scanned for due work.
 */
@Service
public class BattleTimerScheduler {
    public static final int DEFAULT_SCAN_BATCH = 100;

    private final BattleDeadlineStore deadlines;
    private final TimeoutCommandQueue queue;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    public BattleTimerScheduler(BattleDeadlineStore deadlines, TimeoutCommandQueue queue, Clock clock) {
        this(deadlines, queue, clock, ignored -> {});
    }

    @Autowired
    public BattleTimerScheduler(
            BattleDeadlineStore deadlines,
            TimeoutCommandQueue queue,
            Clock clock,
            ApplicationEventPublisher events) {
        this.deadlines = Objects.requireNonNull(deadlines, "deadlines");
        this.queue = Objects.requireNonNull(queue, "queue");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.events = Objects.requireNonNull(events, "events");
    }

    public record ScheduleRequest(UUID battleId, BattleTimeoutKind kind, int roundNumber, Instant fireAt) {
        public ScheduleRequest {
            Objects.requireNonNull(battleId, "battleId");
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(fireAt, "fireAt");
            if (roundNumber < 0 || roundNumber > 10) {
                throw new IllegalArgumentException("roundNumber must be 0..10");
            }
        }
    }

    public record ScheduleResult(String idempotencyKey, UUID deadlineId, Instant fireAt) {}

    public record DeadlineScheduled(Instant fireAt) {}

    public record ScanResult(int dueFound, int newlyEnqueued, int alreadyEnqueued, List<String> keys) {
        public ScanResult {
            keys = List.copyOf(Objects.requireNonNull(keys, "keys"));
        }
    }

    /** Persist (upsert) a deadline keyed by battle/kind/round so restarts do not drop timers. */
    public ScheduleResult schedule(ScheduleRequest request) {
        Instant now = clock.instant();
        String key = idempotencyKey(request.battleId(), request.kind(), request.roundNumber(), request.fireAt());
        UUID id = UUID.nameUUIDFromBytes(key.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        DeadlineRecord record = new DeadlineRecord(
                id, request.battleId(), request.kind(), request.roundNumber(), request.fireAt(), key, false, now);
        deadlines.upsert(record);
        events.publishEvent(new DeadlineScheduled(request.fireAt()));
        return new ScheduleResult(key, id, request.fireAt());
    }

    public void cancel(UUID battleId, BattleTimeoutKind kind, int roundNumber) {
        deadlines.cancel(battleId, kind, roundNumber);
    }

    /**
     * Loads due deadlines from the durable store and enqueues idempotent timeout commands.
     *
     * @return counts of due rows and enqueue outcomes
     */
    public ScanResult scanAndEnqueueDue() {
        return scanAndEnqueueDue(DEFAULT_SCAN_BATCH);
    }

    public ScanResult scanAndEnqueueDue(int limit) {
        Instant now = clock.instant();
        List<DeadlineRecord> due = deadlines.findDue(now, limit);
        int newly = 0;
        int already = 0;
        List<String> keys = new ArrayList<>();
        for (DeadlineRecord d : due) {
            if (d.cancelled()) {
                continue;
            }
            TimeoutCommand cmd = new TimeoutCommand(
                    UUID.randomUUID(), d.battleId(), d.kind(), d.roundNumber(), d.idempotencyKey(), d.fireAt(), now);
            boolean inserted = queue.enqueueIdempotent(cmd);
            if (inserted) {
                newly++;
            } else {
                already++;
            }
            // A duplicate means the durable queue already owns the same command; either outcome
            // makes this deadline complete and prevents an endless rescan after a worker race.
            deadlines.markEnqueued(d.id());
            keys.add(d.idempotencyKey());
        }
        return new ScanResult(due.size(), newly, already, keys);
    }

    public static String idempotencyKey(UUID battleId, BattleTimeoutKind kind, int roundNumber, Instant fireAt) {
        return "battle-timeout:" + battleId + ":" + kind.name() + ":r" + roundNumber + ":" + fireAt.getEpochSecond();
    }
}

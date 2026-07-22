package com.minduel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.common.id.UuidV7;
import com.minduel.common.outbox.OutboxEvent;
import com.minduel.common.outbox.OutboxPublisher;
import com.minduel.common.outbox.OutboxPublisher.PublishBatchResult;
import com.minduel.common.outbox.OutboxRepository;
import com.minduel.common.outbox.OutboxTransport;
import com.minduel.common.time.FixedTimeProvider;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * Integration-style outbox publisher tests: multi-worker exactly-once-visible effects, crash after
 * publish (at-least-once delivery with idempotent side effects), and poison-message dead-lettering.
 */
class OutboxPublisherIntegrationTest {

    @Test
    void multiWorkerExactlyOnceVisibleEffect() throws Exception {
        Instant now = Instant.parse("2026-07-19T10:00:00Z");
        SkipLockedOutboxRepository repo = new SkipLockedOutboxRepository();
        for (int i = 0; i < 40; i++) {
            repo.insert(event("w-" + i, now));
        }

        // Visible side effect is membership in this set (idempotent by event id).
        Set<UUID> visibleEffects = ConcurrentHashMap.newKeySet();
        AtomicInteger transportInvocations = new AtomicInteger();
        OutboxTransport transport = e -> {
            transportInvocations.incrementAndGet();
            visibleEffects.add(e.id());
        };

        FixedTimeProvider clock = FixedTimeProvider.at(now);
        int workers = 4;
        ExecutorService pool = Executors.newFixedThreadPool(workers);
        CountDownLatch done = new CountDownLatch(workers);
        for (int i = 0; i < workers; i++) {
            pool.submit(() -> {
                try {
                    OutboxPublisher publisher = new OutboxPublisher(
                            repo,
                            transport,
                            clock,
                            5,
                            Duration.ofMillis(10),
                            Duration.ofSeconds(1),
                            10);
                    // Drain until empty.
                    for (int round = 0; round < 20; round++) {
                        PublishBatchResult result = publisher.publishBatch();
                        if (result.claimed() == 0) {
                            break;
                        }
                    }
                } finally {
                    done.countDown();
                }
            });
        }
        assertTrue(done.await(30, TimeUnit.SECONDS));
        pool.shutdown();

        assertEquals(40, visibleEffects.size(), "each event produces one visible effect");
        assertEquals(40, repo.publishedIds.size());
        assertEquals(visibleEffects, repo.publishedIds);
        // Invocations may equal effects when transport is pure; still exactly one visible id each.
        assertEquals(40, transportInvocations.get());
    }

    @Test
    void crashAfterPublishStillYieldsExactlyOnceVisibleEffectOnRecovery() {
        Instant now = Instant.parse("2026-07-19T11:00:00Z");
        SkipLockedOutboxRepository repo = new SkipLockedOutboxRepository();
        OutboxEvent event = event("crash-1", now);
        repo.insert(event);

        Set<UUID> visibleEffects = ConcurrentHashMap.newKeySet();
        AtomicBoolean crashOnce = new AtomicBoolean(true);
        AtomicInteger transportCalls = new AtomicInteger();

        // Simulates: side effect applied, then process crashes before markPublished returns cleanly
        // by throwing after recording the effect. Recovery redelivers; transport is idempotent.
        OutboxTransport crashAfterEffect = e -> {
            transportCalls.incrementAndGet();
            visibleEffects.add(e.id());
            if (crashOnce.compareAndSet(true, false)) {
                throw new IllegalStateException("crash after publish side-effect");
            }
        };

        FixedTimeProvider clock = FixedTimeProvider.at(now);
        OutboxPublisher publisher = new OutboxPublisher(
                repo,
                crashAfterEffect,
                clock,
                5,
                Duration.ofMillis(1),
                Duration.ofSeconds(1),
                10);

        PublishBatchResult first = publisher.publishBatch();
        assertEquals(1, first.retried());
        assertEquals(1, visibleEffects.size());
        assertTrue(repo.publishedIds.isEmpty());

        // Backoff elapsed.
        clock.set(now.plusSeconds(1));
        PublishBatchResult second = publisher.publishBatch();
        assertEquals(1, second.published());
        assertEquals(1, visibleEffects.size(), "visible effect remains exactly once");
        assertEquals(2, transportCalls.get(), "redelivery attempted");
        assertTrue(repo.publishedIds.contains(event.id()));
    }

    @Test
    void poisonEventIsDeadLetteredWithoutBlockingOtherEvents() {
        Instant now = Instant.parse("2026-07-19T12:00:00Z");
        SkipLockedOutboxRepository repo = new SkipLockedOutboxRepository();
        OutboxEvent poison = event("poison", now);
        OutboxEvent healthy = event("healthy", now);
        repo.insert(poison);
        repo.insert(healthy);

        Set<UUID> visibleEffects = ConcurrentHashMap.newKeySet();
        OutboxTransport transport = e -> {
            if (e.safePayload().get("tag").equals("poison")) {
                throw new IllegalStateException("poison payload");
            }
            visibleEffects.add(e.id());
        };

        FixedTimeProvider clock = FixedTimeProvider.at(now);
        OutboxPublisher publisher = new OutboxPublisher(
                repo,
                transport,
                clock,
                3,
                Duration.ofMillis(1),
                Duration.ofMillis(50),
                10);

        // Attempt 1 — poison retries, healthy publishes.
        PublishBatchResult batch1 = publisher.publishBatch();
        assertEquals(1, batch1.published());
        assertEquals(1, batch1.retried());
        assertTrue(visibleEffects.contains(healthy.id()));
        assertTrue(repo.publishedIds.contains(healthy.id()));

        // Drain poison through retries to dead-letter.
        for (int i = 0; i < 5; i++) {
            clock.advanceMillis(100);
            publisher.publishBatch();
            if (repo.deadLetterIds.contains(poison.id())) {
                break;
            }
        }

        assertTrue(repo.deadLetterIds.contains(poison.id()), "poison dead-lettered");
        assertEquals(1, visibleEffects.size());
        assertTrue(visibleEffects.contains(healthy.id()));
        assertTrue(!visibleEffects.contains(poison.id()));
    }

    private static OutboxEvent event(String tag, Instant now) {
        return new OutboxEvent(
                UuidV7.newId(Math.floorMod(tag.hashCode(), 1_000_000) + now.toEpochMilli()),
                "battle",
                UuidV7.newId(),
                "battle.result.ready",
                1,
                Map.of("tag", tag),
                now,
                now);
    }

    /** Shared SKIP LOCKED in-memory outbox for multi-worker integration tests. */
    static final class SkipLockedOutboxRepository implements OutboxRepository {
        private final List<Row> rows = new ArrayList<>();
        final Set<UUID> publishedIds = ConcurrentHashMap.newKeySet();
        final Set<UUID> deadLetterIds = ConcurrentHashMap.newKeySet();
        final Map<UUID, Integer> attempts = new HashMap<>();

        @Override
        public synchronized void insert(OutboxEvent event) {
            rows.add(new Row(event, 0, event.availableAt(), false, false, false));
            attempts.put(event.id(), 0);
        }

        @Override
        public synchronized List<ClaimedOutboxRow> claimUnpublished(int limit, Instant now) {
            List<ClaimedOutboxRow> claimed = new ArrayList<>();
            for (Row row : rows) {
                if (claimed.size() >= limit) {
                    break;
                }
                if (row.published || row.deadLetter || row.locked) {
                    continue;
                }
                if (row.availableAt.isAfter(now)) {
                    continue;
                }
                row.locked = true;
                claimed.add(new ClaimedOutboxRow(row.event, row.attempts));
            }
            return List.copyOf(claimed);
        }

        @Override
        public synchronized void markPublished(UUID eventId, Instant publishedAt) {
            Row row = require(eventId);
            row.published = true;
            row.locked = false;
            publishedIds.add(eventId);
        }

        @Override
        public synchronized void markRetry(
                UUID eventId, int attemptCount, Instant nextAvailableAt, String errorCode) {
            Row row = require(eventId);
            row.attempts = attemptCount;
            row.availableAt = nextAvailableAt;
            row.locked = false;
            attempts.put(eventId, attemptCount);
        }

        @Override
        public synchronized void markDeadLetter(
                UUID eventId, int attemptCount, String errorCode, Instant deadLetteredAt) {
            Row row = require(eventId);
            row.attempts = attemptCount;
            row.deadLetter = true;
            row.locked = false;
            deadLetterIds.add(eventId);
            attempts.put(eventId, attemptCount);
        }

        private Row require(UUID id) {
            return rows.stream().filter(r -> r.event.id().equals(id)).findFirst().orElseThrow();
        }

        static final class Row {
            final OutboxEvent event;
            int attempts;
            Instant availableAt;
            boolean published;
            boolean deadLetter;
            boolean locked;

            Row(
                    OutboxEvent event,
                    int attempts,
                    Instant availableAt,
                    boolean published,
                    boolean deadLetter,
                    boolean locked) {
                this.event = event;
                this.attempts = attempts;
                this.availableAt = availableAt;
                this.published = published;
                this.deadLetter = deadLetter;
                this.locked = locked;
            }
        }
    }
}

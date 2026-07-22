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
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class OutboxPublisherTest {

    @Test
    void claimsWithSkipLockedSemanticsPublishesAndMarksSuccess() {
        Instant now = Instant.parse("2026-07-18T12:00:00Z");
        InMemoryOutboxRepository repo = new InMemoryOutboxRepository();
        OutboxEvent event = event("e1", now);
        repo.insert(event);

        List<UUID> published = new CopyOnWriteArrayList<>();
        OutboxPublisher publisher = new OutboxPublisher(
                repo,
                e -> published.add(e.id()),
                FixedTimeProvider.at(now),
                3,
                Duration.ofSeconds(1),
                Duration.ofSeconds(30),
                10);

        PublishBatchResult result = publisher.publishBatch();
        assertEquals(1, result.claimed());
        assertEquals(1, result.published());
        assertEquals(0, result.retried());
        assertEquals(0, result.deadLettered());
        assertEquals(List.of(event.id()), published);
        assertTrue(repo.publishedIds.contains(event.id()));
    }

    @Test
    void retryUsesBoundedBackoffThenDeadLetters() {
        Instant now = Instant.parse("2026-07-18T12:00:00Z");
        FixedTimeProvider clock = FixedTimeProvider.at(now);
        InMemoryOutboxRepository repo = new InMemoryOutboxRepository();
        OutboxEvent event = event("e2", now);
        repo.insert(event);

        AtomicInteger attempts = new AtomicInteger();
        OutboxTransport failing = e -> {
            attempts.incrementAndGet();
            throw new IllegalStateException("broker down");
        };

        OutboxPublisher publisher =
                new OutboxPublisher(repo, failing, clock, 3, Duration.ofSeconds(2), Duration.ofMinutes(5), 10);

        PublishBatchResult first = publisher.publishBatch();
        assertEquals(1, first.retried());
        assertEquals(0, first.deadLettered());
        assertEquals(1, repo.attempts.get(event.id()));
        assertEquals(now.plusSeconds(2), repo.nextAvailable.get(event.id()));

        // Not available yet — claim skips locked/unavailable rows.
        PublishBatchResult skipped = publisher.publishBatch();
        assertEquals(0, skipped.claimed());

        clock.set(now.plusSeconds(2));
        PublishBatchResult second = publisher.publishBatch();
        assertEquals(1, second.retried());
        assertEquals(2, repo.attempts.get(event.id()));
        // attempt 2 => base * 2^(2-1) = 4s
        assertEquals(now.plusSeconds(2).plusSeconds(4), repo.nextAvailable.get(event.id()));

        clock.set(repo.nextAvailable.get(event.id()));
        PublishBatchResult third = publisher.publishBatch();
        assertEquals(1, third.deadLettered());
        assertEquals(0, third.retried());
        assertTrue(repo.deadLetterIds.contains(event.id()));
        assertEquals(3, attempts.get());
    }

    @Test
    void concurrentClaimUsesSkipLockedSoRowsAreNotDoublePublished() throws Exception {
        Instant now = Instant.parse("2026-07-18T15:00:00Z");
        InMemoryOutboxRepository repo = new InMemoryOutboxRepository();
        for (int i = 0; i < 20; i++) {
            repo.insert(event("batch-" + i, now));
        }

        List<UUID> published = new CopyOnWriteArrayList<>();
        OutboxTransport transport = e -> {
            published.add(e.id());
            Thread.sleep(5);
        };

        OutboxPublisher p1 = new OutboxPublisher(
                repo, transport, FixedTimeProvider.at(now), 5, Duration.ofSeconds(1), Duration.ofMinutes(1), 10);
        OutboxPublisher p2 = new OutboxPublisher(
                repo, transport, FixedTimeProvider.at(now), 5, Duration.ofSeconds(1), Duration.ofMinutes(1), 10);

        Thread t1 = new Thread(p1::publishBatch);
        Thread t2 = new Thread(p2::publishBatch);
        t1.start();
        t2.start();
        t1.join();
        t2.join();

        assertEquals(published.size(), Set.copyOf(published).size(), "no double publish");
        assertEquals(20, published.size());
        assertEquals(20, repo.publishedIds.size());
    }

    @Test
    void backoffIsBoundedByMax() {
        OutboxPublisher publisher = new OutboxPublisher(
                new InMemoryOutboxRepository(),
                e -> {},
                FixedTimeProvider.atEpochMilli(0),
                10,
                Duration.ofSeconds(2),
                Duration.ofSeconds(30),
                10);
        assertEquals(Duration.ofSeconds(2), publisher.backoffDelay(1));
        assertEquals(Duration.ofSeconds(4), publisher.backoffDelay(2));
        assertEquals(Duration.ofSeconds(30), publisher.backoffDelay(10));
    }

    private static OutboxEvent event(String suffix, Instant now) {
        return new OutboxEvent(
                UuidV7.newId(now.toEpochMilli() + suffix.hashCode()),
                "battle",
                UuidV7.newId(),
                "battle.result.ready",
                1,
                Map.of("tag", suffix),
                now,
                now);
    }

    /**
     * In-memory repository simulating {@code FOR UPDATE SKIP LOCKED}: claimed rows are held until
     * success/retry/dead-letter and concurrent claimers cannot see them.
     */
    static final class InMemoryOutboxRepository implements OutboxRepository {
        private final List<Row> rows = new ArrayList<>();
        final Set<UUID> publishedIds = ConcurrentHashMap.newKeySet();
        final Set<UUID> deadLetterIds = ConcurrentHashMap.newKeySet();
        final Map<UUID, Integer> attempts = new HashMap<>();
        final Map<UUID, Instant> nextAvailable = new HashMap<>();

        @Override
        public synchronized void insert(OutboxEvent event) {
            rows.add(new Row(event, 0, event.availableAt(), false, false, false));
            attempts.put(event.id(), 0);
            nextAvailable.put(event.id(), event.availableAt());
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
            return claimed;
        }

        @Override
        public synchronized void markPublished(UUID eventId, Instant publishedAt) {
            Row row = require(eventId);
            row.published = true;
            row.locked = false;
            publishedIds.add(eventId);
        }

        @Override
        public synchronized void markRetry(UUID eventId, int attemptCount, Instant nextAvailableAt, String errorCode) {
            Row row = require(eventId);
            row.attempts = attemptCount;
            row.availableAt = nextAvailableAt;
            row.locked = false;
            attempts.put(eventId, attemptCount);
            nextAvailable.put(eventId, nextAvailableAt);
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
            return rows.stream()
                    .filter(r -> r.event.id().equals(id))
                    .findFirst()
                    .orElseThrow();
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

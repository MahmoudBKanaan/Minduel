package com.minduel.application.database;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.minduel.common.outbox.OutboxPublisher;
import com.minduel.common.outbox.OutboxRepository;
import com.minduel.common.outbox.OutboxTransport;
import com.minduel.common.time.FixedTimeProvider;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * Controlled in-process database resource-abuse exercise. It sends no external load and verifies
 * that oversized batch configuration is rejected before a claim/write, while the largest approved
 * batch remains usable after rejection.
 */
class DatabaseDdosControlledAbuseTest {

    @Test
    void oversizedBatchIsRejectedWithoutDatabaseWorkAndApprovedCapacityRecovers() {
        AtomicInteger claims = new AtomicInteger();
        OutboxRepository repository = new NoRowsRepository(claims);
        OutboxTransport transport = event -> {};

        assertThrows(
                IllegalArgumentException.class,
                () -> new OutboxPublisher(
                        repository,
                        transport,
                        FixedTimeProvider.at(Instant.parse("2026-07-26T00:00:00Z")),
                        3,
                        Duration.ofSeconds(1),
                        Duration.ofSeconds(30),
                        OutboxPublisher.MAX_BATCH_SIZE + 1));
        assertThat(claims).hasValue(0);

        OutboxPublisher bounded = new OutboxPublisher(
                repository,
                transport,
                FixedTimeProvider.at(Instant.parse("2026-07-26T00:00:31Z")),
                3,
                Duration.ofSeconds(1),
                Duration.ofSeconds(30),
                OutboxPublisher.MAX_BATCH_SIZE);
        assertThat(bounded.publishBatch().claimed()).isZero();
        assertThat(claims).hasValue(1);
    }

    private static final class NoRowsRepository implements OutboxRepository {
        private final AtomicInteger claims;

        private NoRowsRepository(AtomicInteger claims) {
            this.claims = claims;
        }

        @Override
        public void insert(com.minduel.common.outbox.OutboxEvent event) {}

        @Override
        public List<ClaimedOutboxRow> claimUnpublished(int limit, Instant now) {
            assertThat(limit).isLessThanOrEqualTo(OutboxPublisher.MAX_BATCH_SIZE);
            claims.incrementAndGet();
            return List.of();
        }

        @Override
        public void markPublished(java.util.UUID eventId, Instant publishedAt) {
            throw new AssertionError("no durable write expected");
        }

        @Override
        public void markRetry(java.util.UUID eventId, int attemptCount, Instant nextAvailableAt, String errorCode) {
            throw new AssertionError("no durable write expected");
        }

        @Override
        public void markDeadLetter(java.util.UUID eventId, int attemptCount, String errorCode, Instant deadLetteredAt) {
            throw new AssertionError("no durable write expected");
        }
    }
}

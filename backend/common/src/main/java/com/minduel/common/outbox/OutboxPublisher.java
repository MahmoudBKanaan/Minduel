package com.minduel.common.outbox;

import com.minduel.common.outbox.OutboxRepository.ClaimedOutboxRow;
import com.minduel.common.time.TimeProvider;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Polls unpublished outbox rows with {@code FOR UPDATE SKIP LOCKED} claim semantics, publishes via
 * {@link OutboxTransport}, marks success, retries with bounded exponential backoff, and
 * dead-letters after the configured attempt limit.
 */
public final class OutboxPublisher {
    public static final int DEFAULT_MAX_ATTEMPTS = 8;
    public static final Duration DEFAULT_BASE_BACKOFF = Duration.ofSeconds(2);
    public static final Duration DEFAULT_MAX_BACKOFF = Duration.ofMinutes(15);
    public static final int DEFAULT_BATCH_SIZE = 50;
    public static final int MAX_BATCH_SIZE = 100;

    private final OutboxRepository repository;
    private final OutboxTransport transport;
    private final TimeProvider timeProvider;
    private final int maxAttempts;
    private final Duration baseBackoff;
    private final Duration maxBackoff;
    private final int batchSize;

    public OutboxPublisher(OutboxRepository repository, OutboxTransport transport, TimeProvider timeProvider) {
        this(
                repository,
                transport,
                timeProvider,
                DEFAULT_MAX_ATTEMPTS,
                DEFAULT_BASE_BACKOFF,
                DEFAULT_MAX_BACKOFF,
                DEFAULT_BATCH_SIZE);
    }

    public OutboxPublisher(
            OutboxRepository repository,
            OutboxTransport transport,
            TimeProvider timeProvider,
            int maxAttempts,
            Duration baseBackoff,
            Duration maxBackoff,
            int batchSize) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.transport = Objects.requireNonNull(transport, "transport");
        this.timeProvider = Objects.requireNonNull(timeProvider, "timeProvider");
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts must be >= 1");
        }
        if (baseBackoff.isNegative() || baseBackoff.isZero()) {
            throw new IllegalArgumentException("baseBackoff must be positive");
        }
        if (maxBackoff.compareTo(baseBackoff) < 0) {
            throw new IllegalArgumentException("maxBackoff must be >= baseBackoff");
        }
        if (batchSize < 1 || batchSize > MAX_BATCH_SIZE) {
            throw new IllegalArgumentException("batchSize must be between 1 and " + MAX_BATCH_SIZE);
        }
        this.maxAttempts = maxAttempts;
        this.baseBackoff = baseBackoff;
        this.maxBackoff = maxBackoff;
        this.batchSize = batchSize;
    }

    /**
     * Claims and processes one batch. Returns a summary of outcomes.
     *
     * <p>Repository claim methods are responsible for {@code FOR UPDATE SKIP LOCKED}.
     */
    public PublishBatchResult publishBatch() {
        Instant now = timeProvider.now();
        List<ClaimedOutboxRow> claimed = repository.claimUnpublished(batchSize, now);
        int published = 0;
        int retried = 0;
        int deadLettered = 0;
        List<String> errors = new ArrayList<>();

        for (ClaimedOutboxRow row : claimed) {
            OutboxEvent event = row.event();
            int nextAttempts = row.attempts() + 1;
            try {
                transport.publish(event);
                repository.markPublished(event.id(), timeProvider.now());
                published++;
            } catch (Exception ex) {
                String errorCode = sanitizeErrorCode(ex);
                errors.add(event.id() + ":" + errorCode);
                if (nextAttempts >= maxAttempts) {
                    repository.markDeadLetter(event.id(), nextAttempts, errorCode, timeProvider.now());
                    deadLettered++;
                } else {
                    Instant nextAvailable = timeProvider.now().plus(backoffDelay(nextAttempts));
                    repository.markRetry(event.id(), nextAttempts, nextAvailable, errorCode);
                    retried++;
                }
            }
        }
        return new PublishBatchResult(claimed.size(), published, retried, deadLettered, List.copyOf(errors));
    }

    /** Bounded exponential backoff: {@code min(maxBackoff, baseBackoff * 2^(attempt-1))}. */
    public Duration backoffDelay(int attempt) {
        if (attempt < 1) {
            throw new IllegalArgumentException("attempt must be >= 1");
        }
        long multiplier = 1L << Math.min(attempt - 1, 16);
        Duration candidate = baseBackoff.multipliedBy(multiplier);
        return candidate.compareTo(maxBackoff) > 0 ? maxBackoff : candidate;
    }

    private static String sanitizeErrorCode(Exception ex) {
        String name = ex.getClass().getSimpleName();
        if (name.isBlank()) {
            return "PUBLISH_FAILED";
        }
        return name.length() > 80 ? name.substring(0, 80) : name;
    }

    public record PublishBatchResult(int claimed, int published, int retried, int deadLettered, List<String> errors) {
        public PublishBatchResult {
            errors = List.copyOf(errors);
        }

        @Override
        public List<String> errors() {
            return List.copyOf(errors);
        }
    }
}

package com.minduel.matchmaking.application;

import com.minduel.common.redis.RedisKeys;
import com.minduel.matchmaking.application.port.QueueCleanupPort;
import com.minduel.matchmaking.application.port.QueueCleanupPort.OrphanQueueLiveContext;
import com.minduel.matchmaking.application.port.QueueCleanupPort.StaleMembership;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import org.springframework.stereotype.Service;

/**
 * Removes expired queue memberships and clears orphan QUEUE live-context keys (KB §18.3 recovery /
 * queue drift hygiene).
 *
 * <p>Server-only: Android never polls membership TTL. Cleanup is conservative — RESERVATION and
 * BATTLE live contexts are never cleared by this job.
 */
@Service
public class QueueCleanupJob {
    public static final Duration DEFAULT_MEMBERSHIP_STALE_AFTER = RedisKeys.QUEUE_MEMBER_TTL;
    public static final int DEFAULT_BATCH_LIMIT = 500;

    private final QueueCleanupPort cleanup;
    private final Clock clock;
    private final Duration membershipStaleAfter;
    private final int batchLimit;

    @org.springframework.beans.factory.annotation.Autowired
    public QueueCleanupJob(QueueCleanupPort cleanup, Clock clock) {
        this(cleanup, clock, DEFAULT_MEMBERSHIP_STALE_AFTER, DEFAULT_BATCH_LIMIT);
    }

    public QueueCleanupJob(QueueCleanupPort cleanup, Clock clock, Duration membershipStaleAfter, int batchLimit) {
        this.cleanup = Objects.requireNonNull(cleanup, "cleanup");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.membershipStaleAfter = Objects.requireNonNull(membershipStaleAfter, "membershipStaleAfter");
        if (membershipStaleAfter.isZero() || membershipStaleAfter.isNegative()) {
            throw new IllegalArgumentException("membershipStaleAfter must be positive");
        }
        if (batchLimit < 1 || batchLimit > 10_000) {
            throw new IllegalArgumentException("batchLimit out of range");
        }
        this.batchLimit = batchLimit;
    }

    public record CleanupReport(int staleMembershipsRemoved, int orphanLiveContextsCleared, Instant ranAt) {}

    /** Single cleanup pass; safe to schedule periodically. */
    public CleanupReport run() {
        Instant now = clock.instant();
        Instant heartbeatBefore = now.minus(membershipStaleAfter);

        int removed = 0;
        for (StaleMembership stale : cleanup.listStaleMemberships(heartbeatBefore, batchLimit)) {
            if (cleanup.removeStaleMembership(stale.accountId(), stale.membershipId())) {
                // Matching QUEUE live context for this membership becomes orphan-safe to clear.
                cleanup.clearOrphanQueueLiveContext(stale.accountId(), stale.membershipId());
                removed++;
            }
        }

        int orphansCleared = 0;
        for (OrphanQueueLiveContext orphan : cleanup.listOrphanQueueLiveContexts(batchLimit)) {
            if (cleanup.clearOrphanQueueLiveContext(orphan.accountId(), orphan.membershipId())) {
                orphansCleared++;
            }
        }

        return new CleanupReport(removed, orphansCleared, now);
    }
}

package com.minduel.matchmaking.application;

import com.minduel.matchmaking.domain.QueuePartition;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Queue candidate snapshot for retrieval, hard-filter revalidation and ranking (KB §11.5). Does not
 * expose peer private profile fields beyond what ranking requires server-side.
 */
public record MatchCandidate(
        UUID accountId,
        QueuePartition partition,
        Instant joinedAt,
        Duration waitDuration,
        BigDecimal meanVectorConfidence,
        int recentRematchCountWithSeeker,
        String protocolTier,
        UUID competitionVersionId) {
    public MatchCandidate {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(partition, "partition");
        Objects.requireNonNull(joinedAt, "joinedAt");
        Objects.requireNonNull(waitDuration, "waitDuration");
        if (waitDuration.isNegative()) {
            throw new IllegalArgumentException("wait must be non-negative");
        }
        Objects.requireNonNull(meanVectorConfidence, "meanVectorConfidence");
        if (meanVectorConfidence.compareTo(BigDecimal.ZERO) < 0 || meanVectorConfidence.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("meanVectorConfidence must be in [0, 1]");
        }
        if (recentRematchCountWithSeeker < 0) {
            throw new IllegalArgumentException("recentRematchCountWithSeeker must be non-negative");
        }
        Objects.requireNonNull(protocolTier, "protocolTier");
    }

    public MatchCandidate withWait(Duration newWait) {
        return new MatchCandidate(
                accountId,
                partition,
                joinedAt,
                newWait,
                meanVectorConfidence,
                recentRematchCountWithSeeker,
                protocolTier,
                competitionVersionId);
    }
}

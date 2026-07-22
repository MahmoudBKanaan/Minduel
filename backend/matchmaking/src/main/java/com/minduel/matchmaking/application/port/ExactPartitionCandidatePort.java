package com.minduel.matchmaking.application.port;

import com.minduel.matchmaking.application.MatchCandidate;
import com.minduel.matchmaking.domain.QueuePartition;
import java.util.List;
import java.util.UUID;

/**
 * Exact enumeration of active queue members in a partition (Redis sorted set / membership hashes).
 * Used when partition size is at most the exact-scan threshold (KB §11.5).
 */
public interface ExactPartitionCandidatePort {
    /** Active candidates in {@code partition}, excluding {@code seekerAccountId}. */
    List<MatchCandidate> listEligibleInPartition(QueuePartition partition, UUID seekerAccountId);

    /** Current active membership count in the partition (including seeker if present). */
    long partitionSize(QueuePartition partition);
}

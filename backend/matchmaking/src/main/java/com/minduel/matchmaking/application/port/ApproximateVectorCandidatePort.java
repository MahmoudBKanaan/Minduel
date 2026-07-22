package com.minduel.matchmaking.application.port;

import com.minduel.matchmaking.application.MatchCandidate;
import com.minduel.matchmaking.domain.QueuePartition;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Approximate nearest-neighbour candidate retrieval via pgvector HNSW (KB §11.5). Results are a
 * shortlist only — exact pair scoring and hard filters run after retrieval.
 */
public interface ApproximateVectorCandidatePort {
    /**
     * @param partition language/mode/protocol partition (hard isolation)
     * @param seekerAccountId excluded from results
     * @param seekerVector 32-d affinity vector for the seeker
     * @param limit approximate top-k (initial 100)
     */
    List<MatchCandidate> approximateTopK(
            QueuePartition partition,
            UUID seekerAccountId,
            BigDecimal[] seekerVector,
            int limit);
}

package com.minduel.matchmaking.application;

import com.minduel.matchmaking.application.port.ApproximateVectorCandidatePort;
import com.minduel.matchmaking.application.port.ExactPartitionCandidatePort;
import com.minduel.matchmaking.domain.QueuePartition;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Candidate retrieval for random/competition matching (KB §11.5).
 *
 * <ul>
 *   <li>Exact scan + exact ranking path when partition size ≤ 10,000
 *   <li>Above threshold: pgvector HNSW approximate top-k (default 100), then exact re-rank and hard
 *       filters by the caller
 * </ul>
 *
 * Hard filters are never relaxed to reduce wait time; retrieval only bounds who is considered.
 */
@Service
public class CandidateRetrievalService {
    /** KB §11.5 exact-scan ceiling for eligible partition members. */
    public static final long EXACT_SCAN_MAX_CANDIDATES = 10_000L;
    /** Initial approximate shortlist size (tuned via recall/latency testing). */
    public static final int APPROXIMATE_TOP_K = 100;

    public enum RetrievalStrategy {
        EXACT_SCAN,
        APPROXIMATE_HNSW_THEN_EXACT_RERANK
    }

    public record RetrievalRequest(QueuePartition partition, UUID seekerAccountId, BigDecimal[] seekerAffinityVector) {
        public RetrievalRequest {
            Objects.requireNonNull(partition, "partition");
            Objects.requireNonNull(seekerAccountId, "seekerAccountId");
            // Vector required only for approximate path; may be null when partition is small.
            if (seekerAffinityVector != null
                    && seekerAffinityVector.length != WeightedCosineSimilarity.DIMENSION_COUNT) {
                throw new IllegalArgumentException("seekerAffinityVector must have length 32");
            }
            seekerAffinityVector = seekerAffinityVector == null ? null : seekerAffinityVector.clone();
        }

        @Override
        public BigDecimal[] seekerAffinityVector() {
            return seekerAffinityVector == null ? null : seekerAffinityVector.clone();
        }
    }

    public record RetrievalResult(
            RetrievalStrategy strategy,
            long partitionSize,
            List<MatchCandidate> candidates,
            boolean requiresExactRerank) {
        public RetrievalResult {
            Objects.requireNonNull(strategy, "strategy");
            Objects.requireNonNull(candidates, "candidates");
            candidates = List.copyOf(candidates);
            if (partitionSize < 0) {
                throw new IllegalArgumentException("partitionSize must be non-negative");
            }
        }
    }

    private final ExactPartitionCandidatePort exactScan;
    private final ApproximateVectorCandidatePort approximate;
    private final long exactScanMax;
    private final int approximateTopK;

    @org.springframework.beans.factory.annotation.Autowired
    public CandidateRetrievalService(
            ExactPartitionCandidatePort exactScan, ApproximateVectorCandidatePort approximate) {
        this(exactScan, approximate, EXACT_SCAN_MAX_CANDIDATES, APPROXIMATE_TOP_K);
    }

    public CandidateRetrievalService(
            ExactPartitionCandidatePort exactScan,
            ApproximateVectorCandidatePort approximate,
            long exactScanMax,
            int approximateTopK) {
        this.exactScan = Objects.requireNonNull(exactScan, "exactScan");
        this.approximate = Objects.requireNonNull(approximate, "approximate");
        if (exactScanMax < 1) {
            throw new IllegalArgumentException("exactScanMax must be positive");
        }
        if (approximateTopK < 1 || approximateTopK > 10_000) {
            throw new IllegalArgumentException("approximateTopK out of range");
        }
        this.exactScanMax = exactScanMax;
        this.approximateTopK = approximateTopK;
    }

    /**
     * Retrieves candidates for the seeker's partition. Approximate path requires a seeker affinity
     * vector; exact path does not.
     */
    public RetrievalResult retrieve(RetrievalRequest request) {
        Objects.requireNonNull(request, "request");
        long size = exactScan.partitionSize(request.partition());

        if (size <= exactScanMax) {
            List<MatchCandidate> exact =
                    exactScan.listEligibleInPartition(request.partition(), request.seekerAccountId());
            List<MatchCandidate> bounded = exact.stream().limit(exactScanMax).toList();
            return new RetrievalResult(RetrievalStrategy.EXACT_SCAN, size, bounded, true);
        }

        if (request.seekerAffinityVector() == null) {
            throw new IllegalArgumentException("seekerAffinityVector is required for approximate HNSW retrieval");
        }
        List<MatchCandidate> approx = approximate.approximateTopK(
                request.partition(), request.seekerAccountId(), request.seekerAffinityVector(), approximateTopK);
        List<MatchCandidate> bounded = approx.stream().limit(approximateTopK).toList();
        // Caller must exact-rerank and re-apply hard filters on this shortlist.
        return new RetrievalResult(RetrievalStrategy.APPROXIMATE_HNSW_THEN_EXACT_RERANK, size, bounded, true);
    }

    public long exactScanMax() {
        return exactScanMax;
    }

    public int approximateTopK() {
        return approximateTopK;
    }
}

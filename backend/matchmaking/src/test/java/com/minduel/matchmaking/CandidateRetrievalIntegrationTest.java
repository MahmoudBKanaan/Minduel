package com.minduel.matchmaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.CandidateRetrievalService;
import com.minduel.matchmaking.application.CandidateRetrievalService.RetrievalRequest;
import com.minduel.matchmaking.application.CandidateRetrievalService.RetrievalResult;
import com.minduel.matchmaking.application.CandidateRetrievalService.RetrievalStrategy;
import com.minduel.matchmaking.application.CandidateTieBreaker;
import com.minduel.matchmaking.application.MatchCandidate;
import com.minduel.matchmaking.application.PairScoreCalculator;
import com.minduel.matchmaking.application.PairScoreCalculator.ScoreInput;
import com.minduel.matchmaking.application.PairScoreCalculator.ScoreResult;
import com.minduel.matchmaking.application.WeightedCosineSimilarity;
import com.minduel.matchmaking.application.NetworkSuitability.MediaViability;
import com.minduel.matchmaking.application.port.ApproximateVectorCandidatePort;
import com.minduel.matchmaking.application.port.ExactPartitionCandidatePort;
import com.minduel.matchmaking.domain.QueuePartition;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Exact scan vs HNSW approximate shortlist with mandatory exact re-rank (KB §11.5).
 */
final class CandidateRetrievalIntegrationTest {
    private static final Instant T0 = Instant.parse("2026-07-19T22:00:00Z");

    private InMemoryPartitionStore store;
    private CandidateRetrievalService retrieval;
    private PairScoreCalculator scores;
    private CandidateTieBreaker tieBreaker;
    private QueuePartition partition;
    private UUID seeker;

    @BeforeEach
    void setUp() {
        store = new InMemoryPartitionStore();
        retrieval = new CandidateRetrievalService(store, store, 10_000L, 100);
        scores = new PairScoreCalculator();
        tieBreaker = new CandidateTieBreaker();
        partition = QueuePartition.random("en", "v1", "global");
        seeker = UUID.randomUUID();
        store.vectors.put(seeker, unitVector(1.0));
    }

    @Test
    void exactScanWhenPartitionAtOrBelowTenThousandThenExactRerank() {
        for (int i = 0; i < 50; i++) {
            UUID id = UUID.randomUUID();
            store.add(partition, candidate(id, Duration.ofSeconds(10 + i), 0.5 + (i % 10) * 0.05));
            store.vectors.put(id, unitVector(i % 2 == 0 ? 1.0 : 0.2));
        }
        store.partitionSizeOverride = 50;

        RetrievalResult result =
                retrieval.retrieve(new RetrievalRequest(partition, seeker, unitVector(1.0)));
        assertEquals(RetrievalStrategy.EXACT_SCAN, result.strategy());
        assertEquals(50, result.candidates().size());
        assertTrue(result.requiresExactRerank());
        assertEquals(0, store.hnswCalls.get());

        List<Ranked> ranked = exactRerank(seeker, unitVector(1.0), result.candidates());
        assertEquals(result.candidates().size(), ranked.size());
        // Best affinity first among those meeting soft threshold, then tie-break.
        for (int i = 1; i < ranked.size(); i++) {
            assertTrue(ranked.get(i - 1).pairScore().compareTo(ranked.get(i).pairScore()) >= 0
                    || ranked.get(i - 1).pairScore().compareTo(ranked.get(i).pairScore()) == 0);
        }
    }

    @Test
    void hnswShortlistAboveThresholdThenExactRerank() {
        // Simulate large partition: size > 10k but only return top-k from HNSW.
        List<MatchCandidate> approx = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            UUID id = UUID.randomUUID();
            MatchCandidate c = candidate(id, Duration.ofSeconds(i), 0.8);
            approx.add(c);
            store.vectors.put(id, unitVector(i < 10 ? 1.0 : 0.1));
        }
        store.hnswShortlist = approx;
        store.partitionSizeOverride = 10_001;

        RetrievalResult result =
                retrieval.retrieve(new RetrievalRequest(partition, seeker, unitVector(1.0)));
        assertEquals(RetrievalStrategy.APPROXIMATE_HNSW_THEN_EXACT_RERANK, result.strategy());
        assertEquals(100, result.candidates().size());
        assertEquals(1, store.hnswCalls.get());
        assertTrue(result.requiresExactRerank());

        List<Ranked> ranked = exactRerank(seeker, unitVector(1.0), result.candidates());
        assertEquals(100, ranked.size());
        // High-similarity shortlist members rank above low-similarity ones after exact scoring.
        BigDecimal top = ranked.get(0).pairScore();
        BigDecimal bottom = ranked.get(ranked.size() - 1).pairScore();
        assertTrue(top.compareTo(bottom) >= 0);
    }

    @Test
    void exactRerankDoesNotTrustAnnOrderAlone() {
        UUID similar = UUID.randomUUID();
        UUID dissimilar = UUID.randomUUID();
        // ANN returns dissimilar first (wrong order).
        store.hnswShortlist = List.of(
                candidate(dissimilar, Duration.ofSeconds(5), 0.9),
                candidate(similar, Duration.ofSeconds(5), 0.9));
        store.vectors.put(similar, unitVector(1.0));
        store.vectors.put(dissimilar, unitVector(-1.0));
        store.partitionSizeOverride = 50_000;

        RetrievalResult ann =
                retrieval.retrieve(new RetrievalRequest(partition, seeker, unitVector(1.0)));
        assertEquals(dissimilar, ann.candidates().get(0).accountId());

        List<Ranked> ranked = exactRerank(seeker, unitVector(1.0), ann.candidates());
        assertEquals(similar, ranked.get(0).candidate().accountId());
    }

    private List<Ranked> exactRerank(
            UUID seekerId, BigDecimal[] seekerVector, List<MatchCandidate> candidates) {
        List<Ranked> scored = new ArrayList<>();
        for (MatchCandidate c : candidates) {
            BigDecimal[] other = store.vectors.getOrDefault(c.accountId(), unitVector(0));
            ScoreResult score = scores.calculate(new ScoreInput(
                    seekerVector,
                    other,
                    PairScoreCalculator.unitConfidences(),
                    PairScoreCalculator.unitConfidences(),
                    true,
                    true,
                    Duration.ofSeconds(30),
                    c.wait(),
                    "global",
                    "global",
                    MediaViability.HIGH,
                    MediaViability.HIGH,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    null));
            if (!score.available()) {
                continue;
            }
            scored.add(new Ranked(c, score.pairScore()));
        }
        scored.sort(Comparator.comparing(Ranked::pairScore).reversed()
                .thenComparing((a, b) -> tieBreaker.compareDeterministic(a.candidate(), b.candidate())));
        return scored;
    }

    private MatchCandidate candidate(UUID id, Duration wait, double confidence) {
        return new MatchCandidate(
                id,
                partition,
                T0.minus(wait),
                wait,
                BigDecimal.valueOf(confidence),
                0,
                "v1",
                null);
    }

    private static BigDecimal[] unitVector(double sign) {
        BigDecimal[] v = new BigDecimal[WeightedCosineSimilarity.DIMENSION_COUNT];
        Arrays.fill(v, BigDecimal.valueOf(sign));
        return v;
    }

    private record Ranked(MatchCandidate candidate, BigDecimal pairScore) {}

    private static final class InMemoryPartitionStore
            implements ExactPartitionCandidatePort, ApproximateVectorCandidatePort {
        final Map<String, List<MatchCandidate>> byPartition = new HashMap<>();
        final Map<UUID, BigDecimal[]> vectors = new HashMap<>();
        List<MatchCandidate> hnswShortlist = List.of();
        long partitionSizeOverride = -1;
        final AtomicInteger hnswCalls = new AtomicInteger();

        void add(QueuePartition partition, MatchCandidate candidate) {
            byPartition
                    .computeIfAbsent(partition.key(), k -> new ArrayList<>())
                    .add(candidate);
        }

        @Override
        public List<MatchCandidate> listEligibleInPartition(
                QueuePartition partition, UUID seekerAccountId) {
            return byPartition.getOrDefault(partition.key(), List.of()).stream()
                    .filter(c -> !c.accountId().equals(seekerAccountId))
                    .toList();
        }

        @Override
        public long partitionSize(QueuePartition partition) {
            if (partitionSizeOverride >= 0) {
                return partitionSizeOverride;
            }
            return byPartition.getOrDefault(partition.key(), List.of()).size();
        }

        @Override
        public List<MatchCandidate> approximateTopK(
                QueuePartition partition,
                UUID seekerAccountId,
                BigDecimal[] seekerVector,
                int limit) {
            hnswCalls.incrementAndGet();
            return hnswShortlist.stream()
                    .filter(c -> !c.accountId().equals(seekerAccountId))
                    .limit(limit)
                    .toList();
        }
    }
}

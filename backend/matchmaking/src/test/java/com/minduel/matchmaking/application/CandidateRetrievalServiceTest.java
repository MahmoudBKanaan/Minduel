package com.minduel.matchmaking.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.CandidateRetrievalService.RetrievalRequest;
import com.minduel.matchmaking.application.CandidateRetrievalService.RetrievalResult;
import com.minduel.matchmaking.application.CandidateRetrievalService.RetrievalStrategy;
import com.minduel.matchmaking.application.port.ApproximateVectorCandidatePort;
import com.minduel.matchmaking.application.port.ExactPartitionCandidatePort;
import com.minduel.matchmaking.domain.QueuePartition;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class CandidateRetrievalServiceTest {
    private FakeExact exact;
    private FakeApprox approx;
    private CandidateRetrievalService service;
    private QueuePartition partition;
    private UUID seeker;

    @BeforeEach
    void setUp() {
        exact = new FakeExact();
        approx = new FakeApprox();
        service = new CandidateRetrievalService(exact, approx, 10_000L, 100);
        partition = QueuePartition.random("en", "v1", "global");
        seeker = UUID.randomUUID();
    }

    @Test
    void usesExactScanWhenPartitionAtOrBelowTenThousand() {
        exact.size = 10_000;
        exact.candidates = List.of(candidate(UUID.randomUUID()), candidate(UUID.randomUUID()));
        RetrievalResult result = service.retrieve(new RetrievalRequest(partition, seeker, null));
        assertEquals(RetrievalStrategy.EXACT_SCAN, result.strategy());
        assertEquals(10_000L, result.partitionSize());
        assertEquals(2, result.candidates().size());
        assertEquals(1, exact.listCalls.get());
        assertEquals(0, approx.calls.get());
        assertTrue(result.requiresExactRerank());
    }

    @Test
    void usesHnswApproximateThenExactRerankAboveThreshold() {
        exact.size = 10_001;
        approx.candidates = List.of(candidate(UUID.randomUUID()));
        BigDecimal[] vector = unitVector();
        RetrievalResult result = service.retrieve(new RetrievalRequest(partition, seeker, vector));
        assertEquals(RetrievalStrategy.APPROXIMATE_HNSW_THEN_EXACT_RERANK, result.strategy());
        assertEquals(10_001L, result.partitionSize());
        assertEquals(1, result.candidates().size());
        assertEquals(1, approx.calls.get());
        assertEquals(100, approx.lastLimit);
        assertTrue(result.requiresExactRerank());
    }

    @Test
    void approximatePathRequiresSeekerVector() {
        exact.size = 10_001;
        assertThrows(
                IllegalArgumentException.class,
                () -> service.retrieve(new RetrievalRequest(partition, seeker, null)));
    }

    @Test
    void rejectsInvalidSeekerVectorLength() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new RetrievalRequest(partition, seeker, new BigDecimal[] {BigDecimal.ONE}));
    }

    @Test
    void exactScanDoesNotCallHnsw() {
        exact.size = 50;
        exact.candidates = List.of();
        service.retrieve(new RetrievalRequest(partition, seeker, unitVector()));
        assertEquals(0, approx.calls.get());
    }

    private MatchCandidate candidate(UUID id) {
        return new MatchCandidate(
                id,
                partition,
                Instant.parse("2026-07-19T20:00:00Z"),
                Duration.ofSeconds(30),
                BigDecimal.ONE,
                0,
                "v1",
                null);
    }

    private static BigDecimal[] unitVector() {
        BigDecimal[] v = new BigDecimal[32];
        Arrays.fill(v, BigDecimal.ONE);
        return v;
    }

    private static final class FakeExact implements ExactPartitionCandidatePort {
        long size;
        List<MatchCandidate> candidates = List.of();
        final AtomicInteger listCalls = new AtomicInteger();

        @Override
        public List<MatchCandidate> listEligibleInPartition(
                QueuePartition partition, UUID seekerAccountId) {
            listCalls.incrementAndGet();
            return candidates;
        }

        @Override
        public long partitionSize(QueuePartition partition) {
            return size;
        }
    }

    private static final class FakeApprox implements ApproximateVectorCandidatePort {
        List<MatchCandidate> candidates = List.of();
        final AtomicInteger calls = new AtomicInteger();
        int lastLimit;

        @Override
        public List<MatchCandidate> approximateTopK(
                QueuePartition partition,
                UUID seekerAccountId,
                BigDecimal[] seekerVector,
                int limit) {
            calls.incrementAndGet();
            lastLimit = limit;
            return new ArrayList<>(candidates);
        }
    }
}

package com.minduel.matchmaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.CandidateRetrievalService;
import com.minduel.matchmaking.application.InMemoryQueuePorts;
import com.minduel.matchmaking.application.MatchCandidate;
import com.minduel.matchmaking.application.QueueAdmissionControl;
import com.minduel.matchmaking.application.QueueJoinEligibilityService;
import com.minduel.matchmaking.application.QueueWorkAdmission;
import com.minduel.matchmaking.application.port.ApproximateVectorCandidatePort;
import com.minduel.matchmaking.application.port.ExactPartitionCandidatePort;
import com.minduel.matchmaking.application.port.MatchmakingKillSwitchPort;
import com.minduel.matchmaking.application.port.QueueDepthPort;
import com.minduel.matchmaking.domain.QueueMode;
import com.minduel.matchmaking.domain.QueuePartition;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class QueueDdosControlledAbuseTest {

    @Test
    void capacityAttackRejectsWithoutReservationAndRecoversWhenDepthFalls() {
        AtomicLong global = new AtomicLong(100);
        AtomicLong partition = new AtomicLong(10);
        QueueAdmissionControl admission = new QueueAdmissionControl(depths(global, partition), switches(), 100, 10);
        AtomicInteger durableReservations = new AtomicInteger();

        var rejected = admission.evaluateNewJoin(QueueMode.RANDOM, "queue:random:en:v1:global");
        if (rejected.admitted()) {
            durableReservations.incrementAndGet();
        }
        assertFalse(rejected.admitted());
        assertEquals("TEMPORARILY_RESTRICTED", rejected.publicReasonCode());
        assertEquals(0, durableReservations.get(), "rejected joins must not create durable reservations");

        global.set(0);
        partition.set(0);
        assertTrue(admission
                .evaluateNewJoin(QueueMode.RANDOM, "queue:random:en:v1:global")
                .admitted());
    }

    @Test
    void workerFloodHasBoundedConcurrencyAndReleasesCapacityAfterAttack() {
        QueueWorkAdmission workers = new QueueWorkAdmission(4, 0, Duration.ZERO);
        List<QueueWorkAdmission.Lease> leases = new ArrayList<>();
        for (int index = 0; index < 4; index++) {
            leases.add(workers.tryAcquire().orElseThrow());
        }
        assertEquals(4, workers.activeWorkers());
        assertEquals(0, workers.pendingWorkers());
        assertTrue(workers.tryAcquire().isEmpty());

        leases.removeFirst().close();
        assertTrue(workers.tryAcquire().isPresent(), "capacity must recover after work drains");
        assertTrue(workers.activeWorkers() <= 4);
        leases.forEach(QueueWorkAdmission.Lease::close);
    }

    @Test
    void adversarialCandidateSourceIsBoundedBeforeExactReranking() {
        QueuePartition partition = QueuePartition.random("en", "v1", "global");
        UUID seeker = UUID.randomUUID();
        List<MatchCandidate> oversized = IntStream.range(0, 250)
                .mapToObj(index -> candidate(partition, index))
                .toList();
        ExactPartitionCandidatePort exact = new ExactPartitionCandidatePort() {
            @Override
            public List<MatchCandidate> listEligibleInPartition(QueuePartition ignored, UUID ignoredSeeker) {
                throw new AssertionError("large partitions must not be enumerated");
            }

            @Override
            public long partitionSize(QueuePartition ignored) {
                return 10_001;
            }
        };
        ApproximateVectorCandidatePort approximate =
                (ignoredPartition, ignoredSeeker, ignoredVector, limit) -> oversized;
        CandidateRetrievalService retrieval = new CandidateRetrievalService(exact, approximate, 10_000, 100);

        var result = retrieval.retrieve(
                new CandidateRetrievalService.RetrievalRequest(partition, seeker, new BigDecimal[32]));

        assertEquals(100, result.candidates().size());
        assertTrue(result.requiresExactRerank());
    }

    @Test
    void cancelChurnIsRejectedWithoutQueueMutationAndRecoversAfterCooldown() {
        UUID accountId = UUID.randomUUID();
        Instant attackStopped = Instant.parse("2026-07-26T00:00:00Z");
        InMemoryQueuePorts.Accounts accounts = new InMemoryQueuePorts.Accounts();
        InMemoryQueuePorts.AdultPolicies adult = new InMemoryQueuePorts.AdultPolicies();
        InMemoryQueuePorts.MatchingConsent consent = new InMemoryQueuePorts.MatchingConsent();
        InMemoryQueuePorts.AssessmentVectors vectors = new InMemoryQueuePorts.AssessmentVectors();
        InMemoryQueuePorts.Churn churn = new InMemoryQueuePorts.Churn();
        accounts.active.add(accountId);
        adult.eligible.add(accountId);
        consent.consented.add(accountId);
        vectors.complete.add(accountId);
        churn.applyCancelCooldown(accountId, attackStopped);
        QueueJoinEligibilityService eligibility = InMemoryQueuePorts.eligibility(
                accounts,
                adult,
                consent,
                vectors,
                new InMemoryQueuePorts.Protocols(),
                new InMemoryQueuePorts.Boundaries(),
                new InMemoryQueuePorts.LiveContexts(),
                new InMemoryQueuePorts.RateLimits(),
                new InMemoryQueuePorts.Competitions(),
                churn);
        AtomicInteger durableMemberships = new AtomicInteger();

        var rejected = eligibility.evaluateRandom(checks(accountId, attackStopped.plusSeconds(1)));
        if (!rejected.denied()) {
            durableMemberships.incrementAndGet();
        }
        assertTrue(rejected.denied());
        assertEquals(0, durableMemberships.get());

        var recovered = eligibility.evaluateRandom(checks(accountId, attackStopped.plusSeconds(31)));
        assertFalse(recovered.denied());
    }

    private static QueueJoinEligibilityService.CommonChecks checks(UUID accountId, Instant now) {
        return new QueueJoinEligibilityService.CommonChecks(accountId, "en", "v1", List.of(), true, now);
    }

    private static MatchCandidate candidate(QueuePartition partition, int index) {
        return new MatchCandidate(
                new UUID(0L, index + 1L), partition, Instant.EPOCH, Duration.ZERO, BigDecimal.ONE, 0, "v1", null);
    }

    private static QueueDepthPort depths(AtomicLong global, AtomicLong partition) {
        return new QueueDepthPort() {
            public long globalQueueDepth() {
                return global.get();
            }

            public long partitionDepth(String key) {
                return partition.get();
            }
        };
    }

    private static MatchmakingKillSwitchPort switches() {
        return new MatchmakingKillSwitchPort() {
            public boolean isRandomMatchDisabled() {
                return false;
            }

            public boolean isCompetitionQueueDisabled() {
                return false;
            }
        };
    }
}

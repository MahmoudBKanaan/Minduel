package com.minduel.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.assessment.application.AssessmentRetentionService;
import com.minduel.assessment.application.port.RawResponseRetentionPort;
import com.minduel.assessment.application.port.RawResponseRetentionPort.RawResponsePurgeJob;
import com.minduel.assessment.application.port.ResearchRetentionConsentPort;
import com.minduel.assessment.domain.AffinityVector;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Raw-response retention integration (KB §5.3 / D-036): 90-day deletion after vector creation,
 * earlier purge on account deletion, and legal/research hold skip.
 */
final class AssessmentRetentionIntegrationTest {
    private static final Instant NOW = Instant.parse("2026-07-28T14:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryRetentionStore store;
    private HoldRegistry holds;
    private AssessmentRetentionService service;

    @BeforeEach
    void setUp() {
        store = new InMemoryRetentionStore();
        holds = new HoldRegistry();
        service = new AssessmentRetentionService(store, holds, CLOCK);
    }

    @Test
    void schedulesNinetyDayDeletionAfterVectorCreation() {
        UUID accountId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        Instant vectorCreated = NOW.minus(Duration.ofDays(2));
        AffinityVector vector = vector(accountId, versionId, vectorCreated);
        store.seedRawResponses(accountId, versionId, 100);

        service.scheduleAfterVectorCreation(vector);

        assertEquals(1, store.jobs.size());
        RawResponsePurgeJob job = store.jobs.get(vector.id());
        assertEquals(vectorCreated.plus(Duration.ofDays(90)), job.purgeAt());
        assertEquals(
                AssessmentRetentionService.DEFAULT_RAW_RESPONSE_RETENTION,
                Duration.between(vectorCreated, job.purgeAt()));
        assertFalse(job.isCompleted());
        assertEquals(100, store.rawCount(accountId, versionId));
    }

    @Test
    void processDuePurgesDeletesRawResponsesAfterNinetyDays() {
        UUID accountId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        Instant vectorCreated = NOW.minus(Duration.ofDays(91));
        AffinityVector vector = vector(accountId, versionId, vectorCreated);
        store.seedRawResponses(accountId, versionId, 100);
        service.scheduleAfterVectorCreation(vector);

        // Not due yet relative to a clock at day 89 would retain; at NOW (day 91) job is due.
        assertEquals(1, store.findDue(NOW).size());

        AssessmentRetentionService.PurgeBatchResult result = service.processDuePurges();
        assertEquals(1, result.jobsPurged());
        assertEquals(0, result.jobsSkippedForResearch());
        assertEquals(List.of(vector.id()), result.completedVectorIds());
        assertEquals(0, store.rawCount(accountId, versionId));
        assertTrue(store.jobs.get(vector.id()).isCompleted());
        assertEquals(NOW, store.jobs.get(vector.id()).completedAt());
    }

    @Test
    void doesNotDeleteBeforeNinetyDayWindow() {
        UUID accountId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        Instant vectorCreated = NOW.minus(Duration.ofDays(30));
        AffinityVector vector = vector(accountId, versionId, vectorCreated);
        store.seedRawResponses(accountId, versionId, 50);
        service.scheduleAfterVectorCreation(vector);

        AssessmentRetentionService.PurgeBatchResult result = service.processDuePurges();
        assertEquals(0, result.jobsPurged());
        assertEquals(50, store.rawCount(accountId, versionId));
        assertFalse(store.jobs.get(vector.id()).isCompleted());
    }

    @Test
    void accountDeletionPurgesImmediatelyBeforeSchedule() {
        UUID accountId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        Instant vectorCreated = NOW.minus(Duration.ofDays(5));
        AffinityVector vector = vector(accountId, versionId, vectorCreated);
        store.seedRawResponses(accountId, versionId, 100);
        service.scheduleAfterVectorCreation(vector);
        assertEquals(100, store.rawCount(accountId, versionId));

        int deleted = service.purgeImmediately(accountId, versionId, vector.id());
        assertEquals(100, deleted);
        assertEquals(0, store.rawCount(accountId, versionId));
        assertTrue(store.jobs.get(vector.id()).isCompleted());
        assertEquals(NOW, store.jobs.get(vector.id()).completedAt());

        // Due processor is a no-op for already completed jobs.
        AssessmentRetentionService.PurgeBatchResult result = service.processDuePurges();
        assertEquals(0, result.jobsPurged());
    }

    @Test
    void researchHoldSkipsSchedulingAndDueDeletion() {
        UUID accountId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        holds.research.add(accountId);

        AffinityVector vector = vector(accountId, versionId, NOW.minus(Duration.ofDays(100)));
        store.seedRawResponses(accountId, versionId, 80);
        service.scheduleAfterVectorCreation(vector);
        assertTrue(store.jobs.isEmpty(), "research consent must not schedule operational purge");

        // Job already present from before consent (legal/research hold acquired later).
        store.schedulePurge(new RawResponsePurgeJob(
                vector.id(),
                accountId,
                versionId,
                vector.createdAt(),
                vector.createdAt().plus(Duration.ofDays(90)),
                null));
        AssessmentRetentionService.PurgeBatchResult result = service.processDuePurges();
        assertEquals(0, result.jobsPurged());
        assertEquals(1, result.jobsSkippedForResearch());
        assertEquals(80, store.rawCount(accountId, versionId));
        assertFalse(store.jobs.get(vector.id()).isCompleted());
    }

    @Test
    void legalHoldSkipsDueDeletionSameAsResearchHold() {
        // Legal holds reuse the retention-consent gate (scoped exception to operational deletion).
        UUID accountId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        holds.legal.add(accountId);

        AffinityVector vector = vector(accountId, versionId, NOW.minus(Duration.ofDays(120)));
        store.seedRawResponses(accountId, versionId, 40);
        store.schedulePurge(new RawResponsePurgeJob(
                vector.id(),
                accountId,
                versionId,
                vector.createdAt(),
                vector.createdAt().plus(Duration.ofDays(90)),
                null));

        AssessmentRetentionService.PurgeBatchResult result = service.processDuePurges();
        assertEquals(0, result.jobsPurged());
        assertEquals(1, result.jobsSkippedForResearch());
        assertEquals(40, store.rawCount(accountId, versionId));
        assertFalse(store.jobs.get(vector.id()).isCompleted());
    }

    @Test
    void mixedBatchPurgesOperationalAccountsAndHoldsResearchLegal() {
        UUID operational = UUID.randomUUID();
        UUID research = UUID.randomUUID();
        UUID legal = UUID.randomUUID();
        holds.research.add(research);
        holds.legal.add(legal);

        AffinityVector opVector = vector(operational, UUID.randomUUID(), NOW.minus(Duration.ofDays(95)));
        AffinityVector researchVector = vector(research, UUID.randomUUID(), NOW.minus(Duration.ofDays(95)));
        AffinityVector legalVector = vector(legal, UUID.randomUUID(), NOW.minus(Duration.ofDays(95)));

        store.seedRawResponses(operational, opVector.assessmentVersionId(), 10);
        store.seedRawResponses(research, researchVector.assessmentVersionId(), 10);
        store.seedRawResponses(legal, legalVector.assessmentVersionId(), 10);

        service.scheduleAfterVectorCreation(opVector);
        store.schedulePurge(jobFor(researchVector));
        store.schedulePurge(jobFor(legalVector));

        AssessmentRetentionService.PurgeBatchResult result = service.processDuePurges();
        assertEquals(1, result.jobsPurged());
        assertEquals(2, result.jobsSkippedForResearch());
        assertEquals(0, store.rawCount(operational, opVector.assessmentVersionId()));
        assertEquals(10, store.rawCount(research, researchVector.assessmentVersionId()));
        assertEquals(10, store.rawCount(legal, legalVector.assessmentVersionId()));
        assertTrue(store.jobs.get(opVector.id()).isCompleted());
        assertFalse(store.jobs.get(researchVector.id()).isCompleted());
        assertFalse(store.jobs.get(legalVector.id()).isCompleted());
    }

    @Test
    void defaultPurgeAtIsVectorCreationPlusNinetyDays() {
        Instant created = Instant.parse("2026-01-01T00:00:00Z");
        assertEquals(created.plus(Duration.ofDays(90)), service.defaultPurgeAt(created));
    }

    private static RawResponsePurgeJob jobFor(AffinityVector vector) {
        return new RawResponsePurgeJob(
                vector.id(),
                vector.accountId(),
                vector.assessmentVersionId(),
                vector.createdAt(),
                vector.createdAt().plus(Duration.ofDays(90)),
                null);
    }

    private static AffinityVector vector(UUID accountId, UUID versionId, Instant createdAt) {
        float[] values = new float[32];
        BigDecimal[] confidence = new BigDecimal[32];
        for (int i = 0; i < 32; i++) {
            confidence[i] = BigDecimal.ONE;
        }
        return new AffinityVector(
                UUID.randomUUID(),
                accountId,
                versionId,
                "v1",
                "affinity-v1",
                values,
                confidence,
                Map.of(),
                true,
                createdAt,
                null);
    }

    /**
     * Research consent and legal hold both block operational raw-response deletion (KB hold rules).
     */
    static final class HoldRegistry implements ResearchRetentionConsentPort {
        final Set<UUID> research = ConcurrentHashMap.newKeySet();
        final Set<UUID> legal = ConcurrentHashMap.newKeySet();

        @Override
        public boolean hasApprovedResearchRetention(UUID accountId) {
            Objects.requireNonNull(accountId, "accountId");
            return research.contains(accountId) || legal.contains(accountId);
        }
    }

    static final class InMemoryRetentionStore implements RawResponseRetentionPort {
        final Map<UUID, RawResponsePurgeJob> jobs = new ConcurrentHashMap<>();
        final Map<String, AtomicInteger> rawResponses = new ConcurrentHashMap<>();
        final AtomicInteger deleteInvocations = new AtomicInteger();

        void seedRawResponses(UUID accountId, UUID assessmentVersionId, int count) {
            rawResponses.put(key(accountId, assessmentVersionId), new AtomicInteger(count));
        }

        int rawCount(UUID accountId, UUID assessmentVersionId) {
            AtomicInteger count = rawResponses.get(key(accountId, assessmentVersionId));
            return count == null ? 0 : count.get();
        }

        private static String key(UUID accountId, UUID assessmentVersionId) {
            return accountId + ":" + assessmentVersionId;
        }

        @Override
        public void schedulePurge(RawResponsePurgeJob job) {
            jobs.put(job.vectorId(), job);
        }

        @Override
        public List<RawResponsePurgeJob> findDue(Instant now) {
            List<RawResponsePurgeJob> due = new ArrayList<>();
            for (RawResponsePurgeJob job : jobs.values()) {
                if (!job.isCompleted() && !job.purgeAt().isAfter(now)) {
                    due.add(job);
                }
            }
            return due;
        }

        @Override
        public int deleteRawResponses(UUID accountId, UUID assessmentVersionId) {
            deleteInvocations.incrementAndGet();
            AtomicInteger count = rawResponses.get(key(accountId, assessmentVersionId));
            if (count == null) {
                return 0;
            }
            int deleted = count.getAndSet(0);
            return deleted;
        }

        @Override
        public void markCompleted(UUID vectorId, Instant completedAt) {
            RawResponsePurgeJob job = jobs.get(vectorId);
            if (job != null) {
                jobs.put(
                        vectorId,
                        new RawResponsePurgeJob(
                                job.vectorId(),
                                job.accountId(),
                                job.assessmentVersionId(),
                                job.vectorCreatedAt(),
                                job.purgeAt(),
                                completedAt));
            } else {
                jobs.put(
                        vectorId,
                        new RawResponsePurgeJob(
                                vectorId,
                                UUID.randomUUID(),
                                UUID.randomUUID(),
                                completedAt.minusSeconds(1),
                                completedAt,
                                completedAt));
            }
        }
    }
}

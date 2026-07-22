package com.minduel.assessment.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class AssessmentRetentionServiceTest {
    private static final Instant NOW = Instant.parse("2026-07-26T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryRetention retention;
    private Set<UUID> researchAccounts;
    private AssessmentRetentionService service;

    @BeforeEach
    void setUp() {
        retention = new InMemoryRetention();
        researchAccounts = ConcurrentHashMap.newKeySet();
        service = new AssessmentRetentionService(retention, researchAccounts::contains, CLOCK);
    }

    @Test
    void schedulesPurgeNinetyDaysAfterVectorCreation() {
        AffinityVector vector = vector(UUID.randomUUID(), NOW.minus(Duration.ofDays(1)));
        service.scheduleAfterVectorCreation(vector);
        assertEquals(1, retention.jobs.size());
        RawResponsePurgeJob job = retention.jobs.get(vector.id());
        assertEquals(vector.createdAt().plus(Duration.ofDays(90)), job.purgeAt());
        assertFalse(job.isCompleted());
    }

    @Test
    void doesNotScheduleWhenResearchConsentApplies() {
        UUID accountId = UUID.randomUUID();
        researchAccounts.add(accountId);
        service.scheduleAfterVectorCreation(vector(accountId, NOW));
        assertTrue(retention.jobs.isEmpty());
    }

    @Test
    void processDuePurgesDeletesAndSkipsResearch() {
        UUID dueAccount = UUID.randomUUID();
        UUID researchAccount = UUID.randomUUID();
        researchAccounts.add(researchAccount);
        AffinityVector due = vector(dueAccount, NOW.minus(Duration.ofDays(91)));
        AffinityVector research = vector(researchAccount, NOW.minus(Duration.ofDays(100)));
        service.scheduleAfterVectorCreation(due);
        // Force schedule even for research for skip coverage:
        retention.schedulePurge(new RawResponsePurgeJob(
                research.id(),
                researchAccount,
                research.assessmentVersionId(),
                research.createdAt(),
                research.createdAt().plus(Duration.ofDays(90)),
                null));

        AssessmentRetentionService.PurgeBatchResult result = service.processDuePurges();
        assertEquals(1, result.jobsPurged());
        assertEquals(1, result.jobsSkippedForResearch());
        assertEquals(1, retention.deletedCalls.get());
        assertTrue(retention.jobs.get(due.id()).isCompleted());
        assertFalse(retention.jobs.get(research.id()).isCompleted());
    }

    @Test
    void purgeImmediatelySupportsEarlierDeletion() {
        UUID accountId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        UUID vectorId = UUID.randomUUID();
        int deleted = service.purgeImmediately(accountId, versionId, vectorId);
        assertEquals(1, deleted);
        assertEquals(1, retention.deletedCalls.get());
    }

    private static AffinityVector vector(UUID accountId, Instant createdAt) {
        float[] values = new float[32];
        BigDecimal[] confidence = new BigDecimal[32];
        for (int i = 0; i < 32; i++) {
            confidence[i] = BigDecimal.ONE;
        }
        return new AffinityVector(
                UUID.randomUUID(),
                accountId,
                UUID.randomUUID(),
                "v1",
                "affinity-v1",
                values,
                confidence,
                Map.of(),
                true,
                createdAt,
                null);
    }

    static final class InMemoryRetention implements RawResponseRetentionPort {
        final Map<UUID, RawResponsePurgeJob> jobs = new ConcurrentHashMap<>();
        final AtomicInteger deletedCalls = new AtomicInteger();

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
            deletedCalls.incrementAndGet();
            return 1;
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

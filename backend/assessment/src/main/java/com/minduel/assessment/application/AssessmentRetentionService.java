package com.minduel.assessment.application;

import com.minduel.assessment.application.port.RawResponseRetentionPort;
import com.minduel.assessment.application.port.RawResponseRetentionPort.RawResponsePurgeJob;
import com.minduel.assessment.application.port.ResearchRetentionConsentPort;
import com.minduel.assessment.domain.AffinityVector;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Raw assessment-response retention (KB §5.3): schedule deletion 90 days after vector creation
 * unless earlier account deletion already purged data or approved research consent extends retention.
 */
@Service
public class AssessmentRetentionService {
    public static final Duration DEFAULT_RAW_RESPONSE_RETENTION = Duration.ofDays(90);

    private final RawResponseRetentionPort retention;
    private final ResearchRetentionConsentPort researchConsent;
    private final Clock clock;
    private final Duration retentionWindow;

    public AssessmentRetentionService(
            RawResponseRetentionPort retention,
            ResearchRetentionConsentPort researchConsent,
            Clock clock) {
        this(retention, researchConsent, clock, DEFAULT_RAW_RESPONSE_RETENTION);
    }

    public AssessmentRetentionService(
            RawResponseRetentionPort retention,
            ResearchRetentionConsentPort researchConsent,
            Clock clock,
            Duration retentionWindow) {
        this.retention = Objects.requireNonNull(retention, "retention");
        this.researchConsent = Objects.requireNonNull(researchConsent, "researchConsent");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.retentionWindow = Objects.requireNonNull(retentionWindow, "retentionWindow");
        if (retentionWindow.isZero() || retentionWindow.isNegative()) {
            throw new IllegalArgumentException("retentionWindow must be positive");
        }
    }

    /** Default purge instant: vector creation + 90 days. */
    public Instant defaultPurgeAt(Instant vectorCreatedAt) {
        Objects.requireNonNull(vectorCreatedAt, "vectorCreatedAt");
        return vectorCreatedAt.plus(retentionWindow);
    }

    /**
     * Schedules raw-response purge after vector creation. No-op when approved research retention
     * consent applies.
     */
    @Transactional
    public void scheduleAfterVectorCreation(AffinityVector vector) {
        Objects.requireNonNull(vector, "vector");
        if (researchConsent.hasApprovedResearchRetention(vector.accountId())) {
            return;
        }
        Instant purgeAt = defaultPurgeAt(vector.createdAt());
        retention.schedulePurge(new RawResponsePurgeJob(
                vector.id(),
                vector.accountId(),
                vector.assessmentVersionId(),
                vector.createdAt(),
                purgeAt,
                null));
    }

    /**
     * Immediate purge path for account deletion / earlier deletion requests (before the 90-day
     * schedule).
     */
    @Transactional
    public int purgeImmediately(UUID accountId, UUID assessmentVersionId, UUID vectorId) {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(assessmentVersionId, "assessmentVersionId");
        int deleted = retention.deleteRawResponses(accountId, assessmentVersionId);
        if (vectorId != null) {
            retention.markCompleted(vectorId, clock.instant());
        }
        return deleted;
    }

    /** Processes due purge jobs; skips accounts with active research retention consent. */
    @Transactional
    public PurgeBatchResult processDuePurges() {
        Instant now = clock.instant();
        List<RawResponsePurgeJob> due = retention.findDue(now);
        int purged = 0;
        int skippedResearch = 0;
        List<UUID> completedVectors = new ArrayList<>();
        for (RawResponsePurgeJob job : due) {
            if (researchConsent.hasApprovedResearchRetention(job.accountId())) {
                skippedResearch++;
                continue;
            }
            retention.deleteRawResponses(job.accountId(), job.assessmentVersionId());
            retention.markCompleted(job.vectorId(), now);
            completedVectors.add(job.vectorId());
            purged++;
        }
        return new PurgeBatchResult(purged, skippedResearch, List.copyOf(completedVectors));
    }

    public record PurgeBatchResult(int jobsPurged, int jobsSkippedForResearch, List<UUID> completedVectorIds) {
        public PurgeBatchResult {
            completedVectorIds = List.copyOf(completedVectorIds);
        }
    }
}

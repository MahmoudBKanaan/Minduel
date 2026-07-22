package com.minduel.assessment.infrastructure.persistence;

import com.minduel.assessment.domain.AssessmentProgress;
import com.minduel.assessment.domain.AssessmentProgressRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class AssessmentProgressRepositoryAdapter implements AssessmentProgressRepository {
    private final SpringDataAssessmentProgressRepository progress;

    AssessmentProgressRepositoryAdapter(SpringDataAssessmentProgressRepository progress) {
        this.progress = progress;
    }

    @Override
    @Transactional
    public AssessmentProgress create(AssessmentProgress state) {
        return toDomain(progress.saveAndFlush(new AssessmentProgressEntity(
                state.id(),
                state.accountId(),
                state.assessmentVersionId(),
                state.status(),
                state.lastOrdinal(),
                state.clientRevision(),
                state.serverRevision(),
                state.startedAt(),
                state.updatedAt(),
                state.completedAt())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AssessmentProgress> findActive(UUID accountId, UUID assessmentVersionId) {
        return progress.findByAccountIdAndAssessmentVersionIdAndStatus(accountId, assessmentVersionId, "IN_PROGRESS")
                .map(AssessmentProgressRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional
    public boolean advance(
            UUID id,
            UUID accountId,
            long expectedServerRevision,
            long clientRevision,
            int lastOrdinal,
            Instant updatedAt) {
        return progress.advanceIfCurrent(id, accountId, expectedServerRevision, clientRevision, lastOrdinal, updatedAt)
                == 1;
    }

    @Override
    @Transactional
    public boolean complete(
            UUID id, UUID accountId, long expectedServerRevision, long clientRevision, Instant completedAt) {
        return progress.completeIfCurrent(id, accountId, expectedServerRevision, clientRevision, completedAt) == 1;
    }

    private static AssessmentProgress toDomain(AssessmentProgressEntity entity) {
        return new AssessmentProgress(
                entity.getId(),
                entity.getAccountId(),
                entity.getAssessmentVersionId(),
                entity.getStatus(),
                entity.getLastOrdinal(),
                entity.getClientRevision(),
                entity.getServerRevision(),
                entity.getStartedAt(),
                entity.getUpdatedAt(),
                entity.getCompletedAt());
    }
}

package com.minduel.assessment.infrastructure.persistence;

import com.minduel.assessment.domain.AssessmentResponse;
import com.minduel.assessment.domain.AssessmentResponseRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class AssessmentResponseRepositoryAdapter implements AssessmentResponseRepository {
    private final SpringDataAssessmentResponseRepository responses;
    private final EntityManager entityManager;

    AssessmentResponseRepositoryAdapter(SpringDataAssessmentResponseRepository responses, EntityManager entityManager) {
        this.responses = responses;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public AssessmentResponse create(AssessmentResponse response) {
        AssessmentResponseEntity entity = new AssessmentResponseEntity(
                response.id(),
                response.progressId(),
                response.itemId(),
                response.answer(),
                response.clientCommandId(),
                response.answeredAt(),
                response.updatedAt());
        entityManager.persist(entity);
        entityManager.flush();
        return toDomain(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AssessmentResponse> findByProgressAndItem(UUID progressId, UUID itemId) {
        return responses
                .findByProgressIdAndItemId(progressId, itemId)
                .map(AssessmentResponseRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AssessmentResponse> findByProgressAndClientCommand(UUID progressId, UUID clientCommandId) {
        return responses
                .findByProgressIdAndClientCommandId(progressId, clientCommandId)
                .map(AssessmentResponseRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public int countByProgress(UUID progressId) {
        return Math.toIntExact(responses.countByProgressId(progressId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AssessmentResponse> findByProgress(UUID progressId) {
        return responses.findByProgressId(progressId).stream()
                .map(AssessmentResponseRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean revise(
            UUID id,
            UUID progressId,
            Instant expectedUpdatedAt,
            short answer,
            UUID clientCommandId,
            Instant updatedAt) {
        return responses.reviseIfCurrent(id, progressId, expectedUpdatedAt, answer, clientCommandId, updatedAt) == 1;
    }

    private static AssessmentResponse toDomain(AssessmentResponseEntity entity) {
        return new AssessmentResponse(
                entity.getId(),
                entity.getProgressId(),
                entity.getItemId(),
                entity.getAnswer(),
                entity.getClientCommandId(),
                entity.getAnsweredAt(),
                entity.getUpdatedAt());
    }
}

package com.minduel.safety.infrastructure.persistence;

import com.minduel.safety.domain.Appeal;
import com.minduel.safety.domain.AppealRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class AppealRepositoryAdapter implements AppealRepository {
    private final SpringDataAppealRepository appeals;
    private final EntityManager entityManager;

    AppealRepositoryAdapter(SpringDataAppealRepository appeals, EntityManager entityManager) {
        this.appeals = appeals;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public Appeal submit(Appeal appeal) {
        AppealEntity entity = new AppealEntity(
                appeal.id(),
                appeal.moderationActionId(),
                appeal.appellantAccountId(),
                appeal.statementCiphertext(),
                appeal.state(),
                appeal.reviewerId(),
                appeal.submittedAt(),
                appeal.decidedAt(),
                appeal.decision());
        try {
            entityManager.persist(entity);
            entityManager.flush();
        } catch (org.hibernate.exception.ConstraintViolationException ex) {
            throw new DataIntegrityViolationException("appeal already exists", ex);
        }
        return toDomain(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Appeal> findById(UUID id) {
        return appeals.findById(id).map(AppealRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Appeal> findActionAppeals(UUID moderationActionId) {
        return appeals.findByModerationActionIdOrderBySubmittedAtDesc(moderationActionId).stream()
                .map(AppealRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Appeal> findAppellantAppeals(UUID appellantAccountId) {
        return appeals.findByAppellantAccountIdOrderBySubmittedAtDesc(appellantAccountId).stream()
                .map(AppealRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Appeal> findReviewQueue(String state) {
        return appeals.findByStateOrderBySubmittedAtAsc(state).stream()
                .map(AppealRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean decide(
            UUID appealId,
            String expectedState,
            String nextState,
            UUID reviewerId,
            Instant decidedAt,
            String decision) {
        return appeals.decideIfCurrent(appealId, expectedState, nextState, reviewerId, decidedAt, decision) == 1;
    }

    private static Appeal toDomain(AppealEntity entity) {
        return new Appeal(
                entity.getId(),
                entity.getModerationActionId(),
                entity.getAppellantAccountId(),
                entity.getStatementCiphertext(),
                entity.getState(),
                entity.getReviewerId(),
                entity.getSubmittedAt(),
                entity.getDecidedAt(),
                entity.getDecision());
    }
}

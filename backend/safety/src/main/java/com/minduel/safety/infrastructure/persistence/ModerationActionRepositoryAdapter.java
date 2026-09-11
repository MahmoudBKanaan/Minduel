package com.minduel.safety.infrastructure.persistence;

import com.minduel.safety.domain.ModerationAction;
import com.minduel.safety.domain.ModerationActionRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ModerationActionRepositoryAdapter implements ModerationActionRepository {
    private final SpringDataModerationActionRepository actions;
    private final EntityManager entityManager;

    ModerationActionRepositoryAdapter(SpringDataModerationActionRepository actions, EntityManager entityManager) {
        this.actions = actions;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public ModerationAction record(ModerationAction action) {
        ModerationActionEntity entity = new ModerationActionEntity(
                action.id(),
                action.caseId(),
                action.targetAccountId(),
                action.actionType(),
                action.reasonCode(),
                action.startsAt(),
                action.endsAt(),
                action.actorId(),
                action.createdAt());
        try {
            entityManager.persist(entity);
            entityManager.flush();
        } catch (org.hibernate.exception.ConstraintViolationException ex) {
            throw new DataIntegrityViolationException("moderation action already exists", ex);
        }
        return toDomain(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ModerationAction> findById(UUID id) {
        return actions.findById(id).map(ModerationActionRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ModerationAction> findCaseActions(UUID caseId) {
        return actions.findByCaseIdOrderByCreatedAtDesc(caseId).stream()
                .map(ModerationActionRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ModerationAction> findTargetActions(UUID targetAccountId) {
        return actions.findByTargetAccountIdOrderByStartsAtDesc(targetAccountId).stream()
                .map(ModerationActionRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ModerationAction> findEffectiveActions(UUID targetAccountId, Instant at) {
        return actions.findEffective(targetAccountId, at).stream()
                .map(ModerationActionRepositoryAdapter::toDomain)
                .toList();
    }

    private static ModerationAction toDomain(ModerationActionEntity entity) {
        return new ModerationAction(
                entity.getId(),
                entity.getCaseId(),
                entity.getTargetAccountId(),
                entity.getActionType(),
                entity.getReasonCode(),
                entity.getStartsAt(),
                entity.getEndsAt(),
                entity.getActorId(),
                entity.getCreatedAt());
    }
}

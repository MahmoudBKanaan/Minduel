package com.minduel.progression.infrastructure.persistence;

import com.minduel.progression.domain.ProgressionIntegrityAction;
import com.minduel.progression.domain.ProgressionIntegrityActionRepository;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ProgressionIntegrityActionRepositoryAdapter implements ProgressionIntegrityActionRepository {
    private final SpringDataProgressionIntegrityActionRepository actions;
    private final EntityManager entityManager;

    ProgressionIntegrityActionRepositoryAdapter(
            SpringDataProgressionIntegrityActionRepository actions, EntityManager entityManager) {
        this.actions = actions;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public ProgressionIntegrityAction record(ProgressionIntegrityAction action) {
        ProgressionIntegrityActionEntity entity = new ProgressionIntegrityActionEntity(
                action.id(),
                action.experienceAwardId(),
                action.action(),
                action.reasonCode(),
                action.requestedBy(),
                action.approvedBy(),
                action.createdAt());
        try {
            entityManager.persist(entity);
            entityManager.flush();
        } catch (org.hibernate.exception.ConstraintViolationException ex) {
            throw new DataIntegrityViolationException("progression integrity action already exists", ex);
        }
        return toDomain(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ProgressionIntegrityAction> findById(UUID id) {
        return actions.findById(id).map(ProgressionIntegrityActionRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProgressionIntegrityAction> findAwardActions(UUID experienceAwardId) {
        return actions.findByExperienceAwardIdOrderByCreatedAtDesc(experienceAwardId).stream()
                .map(ProgressionIntegrityActionRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProgressionIntegrityAction> findRequestedActions(UUID requestedBy) {
        return actions.findByRequestedByOrderByCreatedAtDesc(requestedBy).stream()
                .map(ProgressionIntegrityActionRepositoryAdapter::toDomain)
                .toList();
    }

    private static ProgressionIntegrityAction toDomain(ProgressionIntegrityActionEntity entity) {
        return new ProgressionIntegrityAction(
                entity.getId(),
                entity.getExperienceAwardId(),
                entity.getAction(),
                entity.getReasonCode(),
                entity.getRequestedBy(),
                entity.getApprovedBy(),
                entity.getCreatedAt());
    }
}

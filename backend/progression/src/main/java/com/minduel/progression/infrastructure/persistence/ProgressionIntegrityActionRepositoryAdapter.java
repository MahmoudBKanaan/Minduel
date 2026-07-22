package com.minduel.progression.infrastructure.persistence;

import com.minduel.progression.domain.ProgressionIntegrityAction;
import com.minduel.progression.domain.ProgressionIntegrityActionRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ProgressionIntegrityActionRepositoryAdapter implements ProgressionIntegrityActionRepository {
    private final SpringDataProgressionIntegrityActionRepository actions;

    ProgressionIntegrityActionRepositoryAdapter(SpringDataProgressionIntegrityActionRepository actions) {
        this.actions = actions;
    }

    @Override
    @Transactional
    public ProgressionIntegrityAction record(ProgressionIntegrityAction action) {
        return toDomain(actions.saveAndFlush(new ProgressionIntegrityActionEntity(
                action.id(), action.experienceAwardId(), action.action(), action.reasonCode(),
                action.requestedBy(), action.approvedBy(), action.createdAt())));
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
                entity.getId(), entity.getExperienceAwardId(), entity.getAction(), entity.getReasonCode(),
                entity.getRequestedBy(), entity.getApprovedBy(), entity.getCreatedAt());
    }
}

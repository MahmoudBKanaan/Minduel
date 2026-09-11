package com.minduel.progression.infrastructure.persistence;

import com.minduel.progression.application.ProgressionTotalAdjustmentPort;
import com.minduel.progression.domain.ParticipantProgression;
import com.minduel.progression.domain.ParticipantProgressionRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ParticipantProgressionRepositoryAdapter
        implements ParticipantProgressionRepository, ProgressionTotalAdjustmentPort {
    private final SpringDataParticipantProgressionRepository progressions;
    private final EntityManager entityManager;

    ParticipantProgressionRepositoryAdapter(
            SpringDataParticipantProgressionRepository progressions, EntityManager entityManager) {
        this.progressions = progressions;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public ParticipantProgression create(ParticipantProgression progression) {
        ParticipantProgressionEntity entity = new ParticipantProgressionEntity(
                progression.accountId(),
                progression.totalExperience(),
                progression.titleIndex(),
                progression.version(),
                progression.updatedAt());
        try {
            entityManager.persist(entity);
            entityManager.flush();
        } catch (org.hibernate.exception.ConstraintViolationException ex) {
            throw new DataIntegrityViolationException("participant progression already exists", ex);
        }
        return toDomain(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ParticipantProgression> findByAccountId(UUID accountId) {
        return progressions.findByAccountId(accountId).map(ParticipantProgressionRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ParticipantProgression> findByTitle(short titleIndex) {
        return progressions.findByTitleIndexOrderByTotalExperienceDesc(titleIndex).stream()
                .map(ParticipantProgressionRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean applyExperience(UUID accountId, long expectedVersion, BigDecimal amount, short nextTitleIndex) {
        return progressions.applyExperienceIfCurrent(accountId, expectedVersion, amount, nextTitleIndex) == 1;
    }

    @Override
    @Transactional
    public boolean applyCompensatingAdjustment(
            UUID accountId, long expectedVersion, BigDecimal signedDelta, short nextTitleIndex) {
        return progressions.applyCompensatingAdjustmentIfCurrent(
                        accountId, expectedVersion, signedDelta, nextTitleIndex)
                == 1;
    }

    private static ParticipantProgression toDomain(ParticipantProgressionEntity entity) {
        return new ParticipantProgression(
                entity.getAccountId(),
                entity.getTotalExperience(),
                entity.getTitleIndex(),
                entity.getVersion(),
                entity.getUpdatedAt());
    }
}

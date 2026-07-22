package com.minduel.progression.infrastructure.persistence;

import com.minduel.progression.domain.ParticipantProgression;
import com.minduel.progression.domain.ParticipantProgressionRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ParticipantProgressionRepositoryAdapter implements ParticipantProgressionRepository {
    private final SpringDataParticipantProgressionRepository progressions;

    ParticipantProgressionRepositoryAdapter(SpringDataParticipantProgressionRepository progressions) {
        this.progressions = progressions;
    }

    @Override
    @Transactional
    public ParticipantProgression create(ParticipantProgression progression) {
        return toDomain(progressions.saveAndFlush(new ParticipantProgressionEntity(
                progression.accountId(), progression.totalExperience(), progression.titleIndex(),
                progression.version(), progression.updatedAt())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ParticipantProgression> findByAccountId(UUID accountId) {
        return progressions.findByAccountId(accountId)
                .map(ParticipantProgressionRepositoryAdapter::toDomain);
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
    public boolean applyExperience(
            UUID accountId, long expectedVersion, BigDecimal amount, short nextTitleIndex) {
        return progressions.applyExperienceIfCurrent(
                        accountId, expectedVersion, amount, nextTitleIndex)
                == 1;
    }

    private static ParticipantProgression toDomain(ParticipantProgressionEntity entity) {
        return new ParticipantProgression(
                entity.getAccountId(), entity.getTotalExperience(), entity.getTitleIndex(),
                entity.getVersion(), entity.getUpdatedAt());
    }
}

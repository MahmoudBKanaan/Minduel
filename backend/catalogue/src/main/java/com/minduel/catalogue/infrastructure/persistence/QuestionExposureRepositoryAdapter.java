package com.minduel.catalogue.infrastructure.persistence;

import com.minduel.catalogue.domain.QuestionExposure;
import com.minduel.catalogue.domain.QuestionExposureRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class QuestionExposureRepositoryAdapter implements QuestionExposureRepository {
    private static final int MAXIMUM_RECENT_EXPOSURES = 1000;
    private final SpringDataQuestionExposureRepository exposures;

    QuestionExposureRepositoryAdapter(SpringDataQuestionExposureRepository exposures) {
        this.exposures = exposures;
    }

    @Override
    @Transactional
    public QuestionExposure record(QuestionExposure exposure) {
        return toDomain(exposures.saveAndFlush(new QuestionExposureEntity(
                exposure.id(),
                exposure.accountId(),
                exposure.questionVersionId(),
                exposure.battleId(),
                exposure.exposedAt())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<QuestionExposure> find(UUID accountId, UUID questionVersionId, UUID battleId) {
        return exposures
                .findByAccountIdAndQuestionVersionIdAndBattleId(accountId, questionVersionId, battleId)
                .map(QuestionExposureRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<QuestionExposure> findRecentByAccount(UUID accountId, int limit) {
        if (limit < 1 || limit > MAXIMUM_RECENT_EXPOSURES) {
            throw new IllegalArgumentException("limit must be between 1 and 1000");
        }
        return exposures.findByAccountIdOrderByExposedAtDesc(accountId, PageRequest.of(0, limit)).stream()
                .map(QuestionExposureRepositoryAdapter::toDomain)
                .toList();
    }

    private static QuestionExposure toDomain(QuestionExposureEntity entity) {
        return new QuestionExposure(
                entity.getId(),
                entity.getAccountId(),
                entity.getQuestionVersionId(),
                entity.getBattleId(),
                entity.getExposedAt());
    }
}

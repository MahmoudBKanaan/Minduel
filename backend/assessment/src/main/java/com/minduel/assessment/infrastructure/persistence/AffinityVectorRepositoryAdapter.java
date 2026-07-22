package com.minduel.assessment.infrastructure.persistence;

import com.minduel.assessment.domain.AffinityVector;
import com.minduel.assessment.domain.AffinityVectorRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class AffinityVectorRepositoryAdapter implements AffinityVectorRepository {
    private final SpringDataAffinityVectorRepository vectors;

    AffinityVectorRepositoryAdapter(SpringDataAffinityVectorRepository vectors) {
        this.vectors = vectors;
    }

    @Override
    @Transactional
    public AffinityVector create(AffinityVector vector) {
        return toDomain(vectors.saveAndFlush(new AffinityVectorEntity(
                vector.id(),
                vector.accountId(),
                vector.assessmentVersionId(),
                vector.vectorVersion(),
                vector.algorithmVersion(),
                vector.values(),
                vector.confidenceValues(),
                vector.qualityFlags(),
                vector.matchingEnabled(),
                vector.createdAt(),
                vector.supersededAt())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AffinityVector> findCurrentByAccount(UUID accountId) {
        return vectors.findByAccountIdAndSupersededAtIsNull(accountId).map(AffinityVectorRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AffinityVector> findById(UUID id) {
        return vectors.findById(id).map(AffinityVectorRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AffinityVector> findCurrentMatchingEnabled() {
        return vectors.findByMatchingEnabledTrueAndSupersededAtIsNullOrderByCreatedAtDesc().stream()
                .map(AffinityVectorRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean supersedeCurrent(UUID id, UUID accountId, Instant supersededAt) {
        return vectors.supersedeIfCurrent(id, accountId, supersededAt) == 1;
    }

    @Override
    @Transactional
    public boolean updateMatchingEnabled(UUID accountId, boolean matchingEnabled) {
        return vectors.updateMatchingEnabledForCurrent(accountId, matchingEnabled) == 1;
    }

    private static AffinityVector toDomain(AffinityVectorEntity entity) {
        return new AffinityVector(
                entity.getId(),
                entity.getAccountId(),
                entity.getAssessmentVersionId(),
                entity.getVectorVersion(),
                entity.getAlgorithmVersion(),
                entity.getValues(),
                entity.getConfidenceValues(),
                entity.getQualityFlags(),
                entity.isMatchingEnabled(),
                entity.getCreatedAt(),
                entity.getSupersededAt());
    }
}

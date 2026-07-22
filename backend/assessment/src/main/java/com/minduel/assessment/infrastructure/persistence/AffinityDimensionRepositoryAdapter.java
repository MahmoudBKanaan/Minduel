package com.minduel.assessment.infrastructure.persistence;

import com.minduel.assessment.domain.AffinityDimension;
import com.minduel.assessment.domain.AffinityDimensionRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class AffinityDimensionRepositoryAdapter implements AffinityDimensionRepository {
    private final SpringDataAffinityDimensionRepository dimensions;

    AffinityDimensionRepositoryAdapter(SpringDataAffinityDimensionRepository dimensions) {
        this.dimensions = dimensions;
    }

    @Override
    @Transactional
    public AffinityDimension create(AffinityDimension dimension) {
        return toDomain(dimensions.saveAndFlush(new AffinityDimensionEntity(
                dimension.id(),
                dimension.stableKey(),
                dimension.groupKey(),
                dimension.lowPoleKey(),
                dimension.highPoleKey(),
                dimension.version())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AffinityDimension> findById(short id) {
        return dimensions.findById(id).map(AffinityDimensionRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AffinityDimension> findByStableKey(String stableKey) {
        return dimensions.findByStableKey(stableKey).map(AffinityDimensionRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AffinityDimension> findAllOrdered() {
        return dimensions.findAllByOrderByIdAsc().stream()
                .map(AffinityDimensionRepositoryAdapter::toDomain)
                .toList();
    }

    private static AffinityDimension toDomain(AffinityDimensionEntity entity) {
        return new AffinityDimension(
                entity.getId(),
                entity.getStableKey(),
                entity.getGroupKey(),
                entity.getLowPoleKey(),
                entity.getHighPoleKey(),
                entity.getVersion());
    }
}

package com.minduel.assessment.infrastructure.persistence;

import com.minduel.assessment.domain.ItemWeight;
import com.minduel.assessment.domain.ItemWeightRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ItemWeightRepositoryAdapter implements ItemWeightRepository {
    private final SpringDataItemWeightRepository weights;

    ItemWeightRepositoryAdapter(SpringDataItemWeightRepository weights) {
        this.weights = weights;
    }

    @Override
    @Transactional
    public ItemWeight create(ItemWeight weight) {
        return toDomain(weights.saveAndFlush(new ItemWeightEntity(
                new ItemWeightId(weight.assessmentItemId(), weight.dimensionId()), weight.weight())));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ItemWeight> findByItemOrdered(UUID assessmentItemId) {
        return weights.findByIdAssessmentItemIdOrderByIdDimensionIdAsc(assessmentItemId).stream()
                .map(ItemWeightRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public long countByItem(UUID assessmentItemId) {
        return weights.countByIdAssessmentItemId(assessmentItemId);
    }

    private static ItemWeight toDomain(ItemWeightEntity entity) {
        return new ItemWeight(
                entity.getId().getAssessmentItemId(),
                entity.getId().getDimensionId(),
                entity.getWeight());
    }
}

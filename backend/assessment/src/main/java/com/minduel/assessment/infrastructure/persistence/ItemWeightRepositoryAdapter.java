package com.minduel.assessment.infrastructure.persistence;

import com.minduel.assessment.domain.ItemWeight;
import com.minduel.assessment.domain.ItemWeightRepository;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ItemWeightRepositoryAdapter implements ItemWeightRepository {
    private final SpringDataItemWeightRepository weights;
    private final EntityManager entityManager;

    ItemWeightRepositoryAdapter(SpringDataItemWeightRepository weights, EntityManager entityManager) {
        this.weights = weights;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public ItemWeight create(ItemWeight weight) {
        ItemWeightEntity entity = new ItemWeightEntity(
                new ItemWeightId(weight.assessmentItemId(), weight.dimensionId()), weight.weight());
        entityManager.persist(entity);
        entityManager.flush();
        return toDomain(entity);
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
                entity.getId().getAssessmentItemId(), entity.getId().getDimensionId(), entity.getWeight());
    }
}

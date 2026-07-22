package com.minduel.assessment.infrastructure.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Internal storage mechanism; domain callers use ItemWeightRepository. */
interface SpringDataItemWeightRepository extends Repository<ItemWeightEntity, ItemWeightId> {
    ItemWeightEntity saveAndFlush(ItemWeightEntity weight);

    List<ItemWeightEntity> findByIdAssessmentItemIdOrderByIdDimensionIdAsc(UUID assessmentItemId);

    long countByIdAssessmentItemId(UUID assessmentItemId);
}

package com.minduel.assessment.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

/** Internal storage mechanism; callers use the assessment domain repository. */
interface SpringDataAffinityDimensionRepository extends Repository<AffinityDimensionEntity, Short> {
    AffinityDimensionEntity saveAndFlush(AffinityDimensionEntity dimension);

    Optional<AffinityDimensionEntity> findById(short id);

    Optional<AffinityDimensionEntity> findByStableKey(String stableKey);

    List<AffinityDimensionEntity> findAllByOrderByIdAsc();
}

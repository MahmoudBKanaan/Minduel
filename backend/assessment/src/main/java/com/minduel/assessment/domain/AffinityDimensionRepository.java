package com.minduel.assessment.domain;

import java.util.List;
import java.util.Optional;

public interface AffinityDimensionRepository {
    AffinityDimension create(AffinityDimension dimension);

    Optional<AffinityDimension> findById(short id);

    Optional<AffinityDimension> findByStableKey(String stableKey);

    List<AffinityDimension> findAllOrdered();
}

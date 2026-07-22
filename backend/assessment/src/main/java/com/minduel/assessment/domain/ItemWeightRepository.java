package com.minduel.assessment.domain;

import java.util.List;
import java.util.UUID;

public interface ItemWeightRepository {
    ItemWeight create(ItemWeight weight);

    List<ItemWeight> findByItemOrdered(UUID assessmentItemId);

    long countByItem(UUID assessmentItemId);
}

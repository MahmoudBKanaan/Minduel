package com.minduel.assessment.domain;

import java.util.List;
import java.util.UUID;

public interface ConsistencyPairRepository {
    ConsistencyPair create(ConsistencyPair pair);

    List<ConsistencyPair> findByVersion(UUID assessmentVersionId);

    List<ConsistencyPair> findByVersionAndItem(UUID assessmentVersionId, UUID assessmentItemId);
}

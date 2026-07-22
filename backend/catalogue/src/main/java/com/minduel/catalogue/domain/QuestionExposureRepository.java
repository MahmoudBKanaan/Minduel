package com.minduel.catalogue.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface QuestionExposureRepository {
    QuestionExposure record(QuestionExposure exposure);

    Optional<QuestionExposure> find(
            UUID accountId, UUID questionVersionId, UUID battleId);

    List<QuestionExposure> findRecentByAccount(UUID accountId, int limit);
}

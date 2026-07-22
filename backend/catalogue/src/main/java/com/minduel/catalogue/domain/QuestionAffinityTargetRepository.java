package com.minduel.catalogue.domain;

import java.util.Optional;
import java.util.UUID;

public interface QuestionAffinityTargetRepository {
    QuestionAffinityTarget create(QuestionAffinityTarget target);

    Optional<QuestionAffinityTarget> findByVersion(UUID questionVersionId);
}

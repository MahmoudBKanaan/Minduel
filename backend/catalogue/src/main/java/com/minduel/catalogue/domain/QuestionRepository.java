package com.minduel.catalogue.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface QuestionRepository {
    Question create(Question question);

    Optional<Question> findByStableKey(String stableKey);

    List<Question> findActive();

    boolean retire(UUID id, Instant retiredAt);
}

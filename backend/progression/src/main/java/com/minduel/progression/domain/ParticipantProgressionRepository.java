package com.minduel.progression.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ParticipantProgressionRepository {
    ParticipantProgression create(ParticipantProgression progression);

    Optional<ParticipantProgression> findByAccountId(UUID accountId);

    List<ParticipantProgression> findByTitle(short titleIndex);

    boolean applyExperience(UUID accountId, long expectedVersion, BigDecimal amount, short nextTitleIndex);
}

package com.minduel.catalogue.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CompetitionRepository {
    Competition create(Competition competition);

    Optional<Competition> findByStableKey(String stableKey);

    List<Competition> findActive();

    boolean retire(UUID id, Instant retiredAt);
}

package com.minduel.catalogue.domain;

import java.util.Optional;
import java.util.UUID;

public interface CompetitionVectorRepository {
    CompetitionVector create(CompetitionVector vector);

    Optional<CompetitionVector> findByVersion(UUID competitionVersionId);
}

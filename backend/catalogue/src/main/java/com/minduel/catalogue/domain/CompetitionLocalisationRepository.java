package com.minduel.catalogue.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CompetitionLocalisationRepository {
    CompetitionLocalisation create(CompetitionLocalisation localisation);

    Optional<CompetitionLocalisation> findByVersion(UUID competitionVersionId);

    List<CompetitionLocalisation> search(String query, int limit);
}

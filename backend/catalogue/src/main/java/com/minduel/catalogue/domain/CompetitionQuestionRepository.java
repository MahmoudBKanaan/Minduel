package com.minduel.catalogue.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CompetitionQuestionRepository {
    CompetitionQuestion create(CompetitionQuestion association);

    Optional<CompetitionQuestion> find(UUID competitionVersionId, UUID questionVersionId);

    List<CompetitionQuestion> findByCompetitionVersion(UUID competitionVersionId);

    List<CompetitionQuestion> findByQuestionVersion(UUID questionVersionId);
}

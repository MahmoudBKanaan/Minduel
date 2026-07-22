package com.minduel.catalogue.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Internal storage mechanism; domain callers use CompetitionQuestionRepository. */
interface SpringDataCompetitionQuestionRepository
        extends Repository<CompetitionQuestionEntity, CompetitionQuestionId> {
    CompetitionQuestionEntity saveAndFlush(CompetitionQuestionEntity association);

    Optional<CompetitionQuestionEntity> findByCompetitionVersionIdAndQuestionVersionId(
            UUID competitionVersionId, UUID questionVersionId);

    List<CompetitionQuestionEntity> findByCompetitionVersionIdOrderByQuestionVersionId(
            UUID competitionVersionId);

    List<CompetitionQuestionEntity> findByQuestionVersionIdOrderByCompetitionVersionId(
            UUID questionVersionId);
}

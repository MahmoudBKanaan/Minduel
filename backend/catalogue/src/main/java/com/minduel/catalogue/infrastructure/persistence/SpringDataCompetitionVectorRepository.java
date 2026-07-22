package com.minduel.catalogue.infrastructure.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Storage mechanism hidden behind the domain repository. */
interface SpringDataCompetitionVectorRepository extends Repository<CompetitionVectorEntity, UUID> {
    CompetitionVectorEntity saveAndFlush(CompetitionVectorEntity vector);

    Optional<CompetitionVectorEntity> findByCompetitionVersionId(UUID competitionVersionId);
}

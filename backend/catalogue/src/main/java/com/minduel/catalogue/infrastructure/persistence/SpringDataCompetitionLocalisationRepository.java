package com.minduel.catalogue.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal storage mechanism; domain callers use CompetitionLocalisationRepository. */
interface SpringDataCompetitionLocalisationRepository
        extends Repository<CompetitionLocalisationEntity, UUID> {
    CompetitionLocalisationEntity saveAndFlush(CompetitionLocalisationEntity localisation);

    Optional<CompetitionLocalisationEntity> findByCompetitionVersionId(UUID competitionVersionId);

    @Query(value = """
            SELECT localisation.*
              FROM minduel.competition_localisation localisation
             WHERE localisation.search_document @@ websearch_to_tsquery('simple', :query)
             ORDER BY ts_rank(
                 localisation.search_document,
                 websearch_to_tsquery('simple', :query)) DESC,
                 localisation.competition_version_id
             LIMIT :limit
            """, nativeQuery = true)
    List<CompetitionLocalisationEntity> search(
            @Param("query") String query, @Param("limit") int limit);
}

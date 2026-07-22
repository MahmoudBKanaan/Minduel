package com.minduel.catalogue.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal storage mechanism; domain callers use CompetitionRepository. */
interface SpringDataCompetitionRepository extends Repository<CompetitionEntity, UUID> {
    CompetitionEntity saveAndFlush(CompetitionEntity competition);

    Optional<CompetitionEntity> findByStableKey(String stableKey);

    List<CompetitionEntity> findByRetiredAtIsNullOrderByCreatedAtDesc();

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.competition
               SET retired_at = :retiredAt
             WHERE id = :id
               AND retired_at IS NULL
               AND :retiredAt >= created_at
            """, nativeQuery = true)
    int retireIfActive(@Param("id") UUID id, @Param("retiredAt") Instant retiredAt);
}

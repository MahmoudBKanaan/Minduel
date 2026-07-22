package com.minduel.catalogue.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal storage mechanism; domain callers use CompetitionVersionRepository. */
interface SpringDataCompetitionVersionRepository extends Repository<CompetitionVersionEntity, UUID> {
    CompetitionVersionEntity saveAndFlush(CompetitionVersionEntity version);

    Optional<CompetitionVersionEntity> findById(UUID id);

    Optional<CompetitionVersionEntity> findByCompetitionIdAndVersionAndLanguage(
            UUID competitionId, int version, String language);

    List<CompetitionVersionEntity> findByLifecycleAndLanguageOrderByActivatedAtDesc(
            String lifecycle, String language);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.competition_version
               SET lifecycle = 'ACTIVE',
                   approver_id = :approverId,
                   activated_at = :activatedAt
             WHERE id = :id
               AND lifecycle = :expectedLifecycle
               AND author_id <> :approverId
            """, nativeQuery = true)
    int activateIfLifecycle(
            @Param("id") UUID id,
            @Param("expectedLifecycle") String expectedLifecycle,
            @Param("approverId") UUID approverId,
            @Param("activatedAt") Instant activatedAt);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.competition_version
               SET lifecycle = 'SUSPENDED'
             WHERE id = :id
               AND lifecycle = :expectedLifecycle
            """, nativeQuery = true)
    int suspendIfLifecycle(@Param("id") UUID id, @Param("expectedLifecycle") String expectedLifecycle);
}

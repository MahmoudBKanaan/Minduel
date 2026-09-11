package com.minduel.progression.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal persistence mechanism; domain callers use ExperienceAwardRepository. */
interface SpringDataExperienceAwardRepository extends Repository<ExperienceAwardEntity, UUID> {
    ExperienceAwardEntity saveAndFlush(ExperienceAwardEntity award);

    Optional<ExperienceAwardEntity> findByBattleIdAndAccountId(UUID battleId, UUID accountId);

    List<ExperienceAwardEntity> findByAccountIdOrderByCreatedAtDesc(UUID accountId);

    List<ExperienceAwardEntity> findByStatusOrderByCreatedAtAsc(String status);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.experience_award
               SET status = :nextStatus,
                   applied_at = CAST(:appliedAt AS timestamptz)
             WHERE id = :id
               AND status = :expectedStatus
               AND :nextStatus IN ('PENDING', 'APPLIED', 'HELD', 'REVERSED')
               AND (CAST(:appliedAt AS timestamptz) IS NULL
                    OR CAST(:appliedAt AS timestamptz) >= created_at)
            """, nativeQuery = true)
    int transitionIfCurrent(
            @Param("id") UUID id,
            @Param("expectedStatus") String expectedStatus,
            @Param("nextStatus") String nextStatus,
            @Param("appliedAt") Instant appliedAt);
}

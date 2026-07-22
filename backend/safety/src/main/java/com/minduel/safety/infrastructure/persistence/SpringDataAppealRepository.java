package com.minduel.safety.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal persistence mechanism; domain callers use AppealRepository. */
interface SpringDataAppealRepository extends Repository<AppealEntity, UUID> {
    AppealEntity saveAndFlush(AppealEntity appeal);

    Optional<AppealEntity> findById(UUID id);

    List<AppealEntity> findByModerationActionIdOrderBySubmittedAtDesc(UUID moderationActionId);

    List<AppealEntity> findByAppellantAccountIdOrderBySubmittedAtDesc(UUID appellantAccountId);

    List<AppealEntity> findByStateOrderBySubmittedAtAsc(String state);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.appeal
               SET state = :nextState,
                   reviewer_id = :reviewerId,
                   decided_at = :decidedAt,
                   decision = :decision
             WHERE id = :id
               AND state = :expectedState
               AND :nextState IN ('UPHELD', 'MODIFIED', 'OVERTURNED')
               AND :decision IN ('UPHOLD', 'MODIFY', 'OVERTURN')
               AND :decidedAt >= submitted_at
            """, nativeQuery = true)
    int decideIfCurrent(
            @Param("id") UUID id,
            @Param("expectedState") String expectedState,
            @Param("nextState") String nextState,
            @Param("reviewerId") UUID reviewerId,
            @Param("decidedAt") Instant decidedAt,
            @Param("decision") String decision);
}

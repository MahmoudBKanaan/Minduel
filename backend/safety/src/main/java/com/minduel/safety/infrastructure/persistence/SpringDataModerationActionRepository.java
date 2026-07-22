package com.minduel.safety.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal persistence mechanism; domain callers use ModerationActionRepository. */
interface SpringDataModerationActionRepository extends Repository<ModerationActionEntity, UUID> {
    ModerationActionEntity saveAndFlush(ModerationActionEntity action);

    Optional<ModerationActionEntity> findById(UUID id);

    List<ModerationActionEntity> findByCaseIdOrderByCreatedAtDesc(UUID caseId);

    List<ModerationActionEntity> findByTargetAccountIdOrderByStartsAtDesc(UUID targetAccountId);

    @Query(value = """
            SELECT *
              FROM minduel.moderation_action
             WHERE target_account_id = :targetAccountId
               AND starts_at <= :at
               AND (ends_at IS NULL OR ends_at >= :at)
             ORDER BY starts_at DESC
            """, nativeQuery = true)
    List<ModerationActionEntity> findEffective(
            @Param("targetAccountId") UUID targetAccountId, @Param("at") Instant at);
}

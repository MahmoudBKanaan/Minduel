package com.minduel.progression.infrastructure.persistence;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal persistence mechanism; domain callers use ParticipantProgressionRepository. */
interface SpringDataParticipantProgressionRepository extends Repository<ParticipantProgressionEntity, UUID> {
    ParticipantProgressionEntity saveAndFlush(ParticipantProgressionEntity progression);

    Optional<ParticipantProgressionEntity> findByAccountId(UUID accountId);

    List<ParticipantProgressionEntity> findByTitleIndexOrderByTotalExperienceDesc(short titleIndex);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.participant_progression
               SET total_experience = total_experience + :amount,
                   title_index = :nextTitleIndex,
                   version = version + 1
             WHERE account_id = :accountId
               AND version = :expectedVersion
               AND :amount BETWEEN 0 AND 1
               AND total_experience + :amount <= 1000
               AND :nextTitleIndex BETWEEN 0 AND 9
            """, nativeQuery = true)
    int applyExperienceIfCurrent(
            @Param("accountId") UUID accountId,
            @Param("expectedVersion") long expectedVersion,
            @Param("amount") BigDecimal amount,
            @Param("nextTitleIndex") short nextTitleIndex);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.participant_progression
               SET total_experience = total_experience + :signedDelta,
                   title_index = :nextTitleIndex,
                   version = version + 1,
                   updated_at = CURRENT_TIMESTAMP
             WHERE account_id = :accountId
               AND version = :expectedVersion
               AND total_experience + :signedDelta BETWEEN 0 AND 1000
               AND :nextTitleIndex BETWEEN 0 AND 9
            """, nativeQuery = true)
    int applyCompensatingAdjustmentIfCurrent(
            @Param("accountId") UUID accountId,
            @Param("expectedVersion") long expectedVersion,
            @Param("signedDelta") BigDecimal signedDelta,
            @Param("nextTitleIndex") short nextTitleIndex);
}

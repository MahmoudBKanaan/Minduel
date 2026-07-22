package com.minduel.assessment.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal storage mechanism; domain callers use AffinityVectorRepository. */
interface SpringDataAffinityVectorRepository extends Repository<AffinityVectorEntity, UUID> {
    AffinityVectorEntity saveAndFlush(AffinityVectorEntity vector);

    Optional<AffinityVectorEntity> findByAccountIdAndSupersededAtIsNull(UUID accountId);

    Optional<AffinityVectorEntity> findById(UUID id);

    List<AffinityVectorEntity> findByMatchingEnabledTrueAndSupersededAtIsNullOrderByCreatedAtDesc();

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.affinity_vector
               SET superseded_at = :supersededAt,
                   matching_enabled = false
             WHERE id = :id
               AND account_id = :accountId
               AND superseded_at IS NULL
               AND :supersededAt >= created_at
            """, nativeQuery = true)
    int supersedeIfCurrent(
            @Param("id") UUID id,
            @Param("accountId") UUID accountId,
            @Param("supersededAt") Instant supersededAt);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.affinity_vector
               SET matching_enabled = :matchingEnabled
             WHERE account_id = :accountId
               AND superseded_at IS NULL
            """, nativeQuery = true)
    int updateMatchingEnabledForCurrent(
            @Param("accountId") UUID accountId, @Param("matchingEnabled") boolean matchingEnabled);
}

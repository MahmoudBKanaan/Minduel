package com.minduel.safety.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal persistence mechanism; domain callers use PairExclusionRepository. */
interface SpringDataPairExclusionRepository extends Repository<PairExclusionEntity, UUID> {
    PairExclusionEntity saveAndFlush(PairExclusionEntity exclusion);

    Optional<PairExclusionEntity> findById(UUID id);

    Optional<PairExclusionEntity> findByAccountLowAndAccountHighAndActiveTrue(
            UUID accountLow, UUID accountHigh);

    List<PairExclusionEntity> findBySourceCaseIdOrderByCreatedAtDesc(UUID sourceCaseId);

    @Query(value = """
            SELECT *
              FROM minduel.pair_exclusion
             WHERE active
               AND (account_low = :accountId OR account_high = :accountId)
               AND (expires_at IS NULL OR expires_at >= :at)
             ORDER BY created_at DESC
            """, nativeQuery = true)
    List<PairExclusionEntity> findActiveForAccount(
            @Param("accountId") UUID accountId, @Param("at") Instant at);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.pair_exclusion
               SET active = false
             WHERE id = :id
               AND active
               AND created_at = :expectedCreatedAt
            """, nativeQuery = true)
    int deactivateIfActive(
            @Param("id") UUID id, @Param("expectedCreatedAt") Instant expectedCreatedAt);
}

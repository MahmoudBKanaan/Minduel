package com.minduel.notification.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal persistence mechanism; domain callers use PushTokenRepository. */
interface SpringDataPushTokenRepository extends Repository<PushTokenEntity, UUID> {
    PushTokenEntity saveAndFlush(PushTokenEntity token);

    Optional<PushTokenEntity> findById(UUID id);

    Optional<PushTokenEntity> findByProviderAndTokenLookupHash(String provider, byte[] tokenLookupHash);

    @Query(value = """
            SELECT *
              FROM minduel.push_token
             WHERE account_id = :accountId
               AND invalidated_at IS NULL
             ORDER BY last_used_at DESC
            """, nativeQuery = true)
    List<PushTokenEntity> findActiveByAccount(@Param("accountId") UUID accountId);

    @Query(value = """
            SELECT *
              FROM minduel.push_token
             WHERE device_id = :deviceId
               AND invalidated_at IS NULL
             ORDER BY last_used_at DESC
            """, nativeQuery = true)
    List<PushTokenEntity> findActiveByDevice(@Param("deviceId") UUID deviceId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.push_token
               SET last_used_at = :lastUsedAt
             WHERE id = :id
               AND invalidated_at IS NULL
               AND :lastUsedAt >= created_at
            """, nativeQuery = true)
    int touchIfActive(@Param("id") UUID id, @Param("lastUsedAt") Instant lastUsedAt);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.push_token
               SET invalidated_at = :invalidatedAt,
                   last_used_at = GREATEST(last_used_at, :invalidatedAt)
             WHERE id = :id
               AND invalidated_at IS NULL
               AND :invalidatedAt >= created_at
            """, nativeQuery = true)
    int invalidateIfActive(@Param("id") UUID id, @Param("invalidatedAt") Instant invalidatedAt);
}

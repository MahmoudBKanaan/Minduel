package com.minduel.privacy.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal persistence mechanism; domain callers use DeletionTombstoneRepository. */
interface SpringDataDeletionTombstoneRepository extends Repository<DeletionTombstoneEntity, UUID> {
    DeletionTombstoneEntity saveAndFlush(DeletionTombstoneEntity tombstone);

    Optional<DeletionTombstoneEntity> findById(UUID id);

    Optional<DeletionTombstoneEntity> findByAccountHash(byte[] accountHash);

    Optional<DeletionTombstoneEntity> findBySourceRequestId(UUID sourceRequestId);

    @Query(value = """
            SELECT *
              FROM minduel.deletion_tombstone
             WHERE expires_at IS NOT NULL
               AND expires_at <= :at
             ORDER BY expires_at
            """, nativeQuery = true)
    List<DeletionTombstoneEntity> findExpiringOnOrBefore(@Param("at") Instant at);

    @Query("""
            SELECT t
              FROM DeletionTombstoneEntity t
             WHERE t.expiresAt IS NULL OR t.expiresAt > :at
             ORDER BY t.createdAt, t.id
            """)
    List<DeletionTombstoneEntity> findActiveAt(@Param("at") Instant at);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.deletion_tombstone
               SET expires_at = :expiresAt
             WHERE id = :id
               AND expires_at IS NULL
               AND :expiresAt >= created_at
            """, nativeQuery = true)
    int assignExpiryIfUnset(@Param("id") UUID id, @Param("expiresAt") Instant expiresAt);
}

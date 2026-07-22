package com.minduel.identity.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal session persistence mechanism; domain callers use SessionRepository. */
interface SpringDataSessionRepository extends Repository<SessionEntity, UUID> {
    SessionEntity saveAndFlush(SessionEntity session);

    Optional<SessionEntity> findById(UUID id);

    Optional<SessionEntity> findByRefreshTokenHash(byte[] refreshTokenHash);

    Optional<SessionEntity> findByPreviousHash(byte[] previousHash);

    Optional<SessionEntity> findByTokenFamilyIdAndRefreshTokenHash(UUID tokenFamilyId, byte[] refreshTokenHash);

    List<SessionEntity> findByTokenFamilyId(UUID tokenFamilyId);

    List<SessionEntity> findByAccountIdAndExpiresAtAfterAndRevokedAtIsNullOrderByExpiresAtAsc(
            UUID accountId, Instant activeAfter);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            value =
                    """
            UPDATE minduel.session
               SET previous_hash = refresh_token_hash,
                   refresh_token_hash = :nextHash,
                   rotated_at = :rotatedAt,
                   expires_at = :nextExpiry
             WHERE id = :sessionId
               AND refresh_token_hash = :expectedHash
               AND revoked_at IS NULL
               AND reuse_detected_at IS NULL
               AND expires_at > :rotatedAt
            """,
            nativeQuery = true)
    int rotateIfCurrent(
            @Param("sessionId") UUID sessionId,
            @Param("expectedHash") byte[] expectedHash,
            @Param("nextHash") byte[] nextHash,
            @Param("rotatedAt") Instant rotatedAt,
            @Param("nextExpiry") Instant nextExpiry);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            value =
                    """
            UPDATE minduel.session
               SET revoked_at = :revokedAt
             WHERE id = :sessionId
               AND revoked_at IS NULL
               AND issued_at <= :revokedAt
            """,
            nativeQuery = true)
    int revokeIfActive(@Param("sessionId") UUID sessionId, @Param("revokedAt") Instant revokedAt);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            value =
                    """
            UPDATE minduel.session
               SET revoked_at = :revokedAt
             WHERE token_family_id = :familyId
               AND revoked_at IS NULL
               AND issued_at <= :revokedAt
            """,
            nativeQuery = true)
    int revokeFamilyIfActive(@Param("familyId") UUID familyId, @Param("revokedAt") Instant revokedAt);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            value =
                    """
            UPDATE minduel.session
               SET revoked_at = :revokedAt
             WHERE account_id = :accountId
               AND revoked_at IS NULL
               AND issued_at <= :revokedAt
            """,
            nativeQuery = true)
    int revokeAllForAccountIfActive(
            @Param("accountId") UUID accountId, @Param("revokedAt") Instant revokedAt);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            value =
                    """
            UPDATE minduel.session
               SET reuse_detected_at = :detectedAt,
                   revoked_at = COALESCE(revoked_at, :detectedAt)
             WHERE id = :sessionId
               AND reuse_detected_at IS NULL
               AND issued_at <= :detectedAt
            """,
            nativeQuery = true)
    int markReuseIfFirst(@Param("sessionId") UUID sessionId, @Param("detectedAt") Instant detectedAt);
}

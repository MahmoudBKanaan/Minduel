package com.minduel.identity.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SessionRepository {
    Session issue(Session session);

    Optional<Session> findById(UUID sessionId);

    Optional<Session> findByRefreshTokenHash(byte[] refreshTokenHash);

    /** Lookup by previously rotated hash — used for refresh-token reuse detection. */
    Optional<Session> findByPreviousRefreshHash(byte[] previousRefreshHash);

    Optional<Session> findByFamilyAndRefreshHash(UUID tokenFamilyId, byte[] refreshTokenHash);

    List<Session> findActiveByAccount(UUID accountId, Instant activeAfter);

    List<Session> findByTokenFamilyId(UUID tokenFamilyId);

    boolean rotate(
            UUID sessionId,
            byte[] expectedRefreshHash,
            byte[] nextRefreshHash,
            Instant rotatedAt,
            Instant nextExpiry);

    boolean revoke(UUID sessionId, Instant revokedAt);

    /** Revokes all sessions in a token family (refresh-token reuse response). */
    int revokeFamily(UUID tokenFamilyId, Instant revokedAt);

    /** Revokes every non-revoked session for the account (restriction / ban / deletion). */
    int revokeAllForAccount(UUID accountId, Instant revokedAt);

    boolean markReuseDetected(UUID sessionId, Instant detectedAt);
}

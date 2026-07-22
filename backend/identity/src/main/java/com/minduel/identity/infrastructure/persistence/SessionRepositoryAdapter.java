package com.minduel.identity.infrastructure.persistence;

import com.minduel.identity.domain.Session;
import com.minduel.identity.domain.SessionRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
// Optional used by toDomain
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class SessionRepositoryAdapter implements SessionRepository {
    private final SpringDataSessionRepository sessions;

    SessionRepositoryAdapter(SpringDataSessionRepository sessions) {
        this.sessions = sessions;
    }

    @Override
    @Transactional
    public Session issue(Session session) {
        SessionEntity entity = new SessionEntity(
                session.id(),
                session.accountId(),
                session.deviceId(),
                session.tokenFamilyId(),
                session.refreshTokenHash(),
                session.issuedAt(),
                session.expiresAt());
        return toDomain(sessions.saveAndFlush(entity));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Session> findById(UUID sessionId) {
        return sessions.findById(sessionId).map(SessionRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Session> findByRefreshTokenHash(byte[] refreshTokenHash) {
        return sessions.findByRefreshTokenHash(refreshTokenHash).map(SessionRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Session> findByPreviousRefreshHash(byte[] previousRefreshHash) {
        return sessions.findByPreviousHash(previousRefreshHash).map(SessionRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Session> findByFamilyAndRefreshHash(UUID tokenFamilyId, byte[] refreshTokenHash) {
        return sessions.findByTokenFamilyIdAndRefreshTokenHash(tokenFamilyId, refreshTokenHash)
                .map(SessionRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Session> findActiveByAccount(UUID accountId, Instant activeAfter) {
        return sessions
                .findByAccountIdAndExpiresAtAfterAndRevokedAtIsNullOrderByExpiresAtAsc(accountId, activeAfter)
                .stream()
                .map(SessionRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Session> findByTokenFamilyId(UUID tokenFamilyId) {
        return sessions.findByTokenFamilyId(tokenFamilyId).stream()
                .map(SessionRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean rotate(
            UUID sessionId,
            byte[] expectedRefreshHash,
            byte[] nextRefreshHash,
            Instant rotatedAt,
            Instant nextExpiry) {
        return sessions.rotateIfCurrent(
                        sessionId, expectedRefreshHash, nextRefreshHash, rotatedAt, nextExpiry)
                == 1;
    }

    @Override
    @Transactional
    public boolean revoke(UUID sessionId, Instant revokedAt) {
        return sessions.revokeIfActive(sessionId, revokedAt) == 1;
    }

    @Override
    @Transactional
    public int revokeFamily(UUID tokenFamilyId, Instant revokedAt) {
        return sessions.revokeFamilyIfActive(tokenFamilyId, revokedAt);
    }

    @Override
    @Transactional
    public int revokeAllForAccount(UUID accountId, Instant revokedAt) {
        return sessions.revokeAllForAccountIfActive(accountId, revokedAt);
    }

    @Override
    @Transactional
    public boolean markReuseDetected(UUID sessionId, Instant detectedAt) {
        return sessions.markReuseIfFirst(sessionId, detectedAt) == 1;
    }

    private static Session toDomain(SessionEntity entity) {
        return new Session(
                entity.getId(),
                entity.getAccountId(),
                entity.getDeviceId(),
                entity.getTokenFamilyId(),
                entity.getRefreshTokenHash(),
                Optional.ofNullable(entity.getPreviousHash()),
                entity.getIssuedAt(),
                entity.getExpiresAt(),
                Optional.ofNullable(entity.getRotatedAt()),
                Optional.ofNullable(entity.getRevokedAt()),
                Optional.ofNullable(entity.getReuseDetectedAt()));
    }
}

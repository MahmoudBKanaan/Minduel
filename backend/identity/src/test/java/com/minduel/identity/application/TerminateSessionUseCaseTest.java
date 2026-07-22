package com.minduel.identity.application;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.identity.application.port.PresenceInvalidationPort;
import com.minduel.identity.domain.Session;
import com.minduel.identity.domain.SessionRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TerminateSessionUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-07-19T21:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemorySessions sessions;
    private AtomicInteger presence;
    private AtomicBoolean recentAuth;
    private TerminateSessionUseCase useCase;
    private UUID accountId;
    private UUID otherDeviceSessionId;

    @BeforeEach
    void setUp() {
        sessions = new InMemorySessions();
        presence = new AtomicInteger();
        recentAuth = new AtomicBoolean(true);
        accountId = UUID.randomUUID();
        otherDeviceSessionId = UUID.randomUUID();
        sessions.issue(Session.issue(
                otherDeviceSessionId,
                accountId,
                UUID.randomUUID(),
                UUID.randomUUID(),
                new byte[] {1},
                NOW.minusSeconds(100),
                NOW.plusSeconds(1000)));
        PresenceInvalidationPort port = (a, s) -> presence.incrementAndGet();
        useCase = new TerminateSessionUseCase(
                sessions, port, CLOCK, (actor, now, window) -> recentAuth.get());
    }

    @Test
    void terminatesOwnedSessionWhenRecentlyAuthenticated() {
        assertTrue(useCase.terminate(
                        new DeleteSessionCommand(otherDeviceSessionId, "idempotency-key-60"),
                        new ActorContext(UUID.randomUUID(), Optional.of(accountId), "ip"))
                .terminated());
        assertTrue(sessions.byId.get(otherDeviceSessionId).isRevoked());
        assertTrue(presence.get() >= 1);
    }

    @Test
    void requiresOwnershipAndRecentAuthentication() {
        recentAuth.set(false);
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.terminate(
                        new DeleteSessionCommand(otherDeviceSessionId, "idempotency-key-61"),
                        new ActorContext(UUID.randomUUID(), Optional.of(accountId), "ip")));

        recentAuth.set(true);
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.terminate(
                        new DeleteSessionCommand(otherDeviceSessionId, "idempotency-key-62"),
                        new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "ip")));

        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.terminate(
                        new DeleteSessionCommand(otherDeviceSessionId, "idempotency-key-63"),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "ip")));
    }

    @Test
    void missingSessionIsIdempotentSuccess() {
        assertTrue(useCase.terminate(
                        new DeleteSessionCommand(UUID.randomUUID(), "idempotency-key-64"),
                        new ActorContext(UUID.randomUUID(), Optional.of(accountId), "ip"))
                .terminated());
    }

    static final class InMemorySessions implements SessionRepository {
        final Map<UUID, Session> byId = new ConcurrentHashMap<>();

        @Override
        public Session issue(Session session) {
            byId.put(session.id(), session);
            return session;
        }

        @Override
        public Optional<Session> findById(UUID sessionId) {
            return Optional.ofNullable(byId.get(sessionId));
        }

        @Override
        public Optional<Session> findByRefreshTokenHash(byte[] refreshTokenHash) {
            return Optional.empty();
        }

        @Override
        public Optional<Session> findByPreviousRefreshHash(byte[] previousRefreshHash) {
            return Optional.empty();
        }

        @Override
        public Optional<Session> findByFamilyAndRefreshHash(UUID tokenFamilyId, byte[] refreshTokenHash) {
            return Optional.empty();
        }

        @Override
        public List<Session> findActiveByAccount(UUID accountId, Instant activeAfter) {
            return List.of();
        }

        @Override
        public List<Session> findByTokenFamilyId(UUID tokenFamilyId) {
            return List.of();
        }

        @Override
        public boolean rotate(
                UUID sessionId,
                byte[] expectedRefreshHash,
                byte[] nextRefreshHash,
                Instant rotatedAt,
                Instant nextExpiry) {
            return false;
        }

        @Override
        public boolean revoke(UUID sessionId, Instant revokedAt) {
            Session s = byId.get(sessionId);
            if (s == null) {
                return false;
            }
            byId.put(sessionId, s.revoke(revokedAt));
            return true;
        }

        @Override
        public int revokeFamily(UUID tokenFamilyId, Instant revokedAt) {
            return 0;
        }

        @Override
        public int revokeAllForAccount(UUID accountId, Instant revokedAt) {
            return 0;
        }

        @Override
        public boolean markReuseDetected(UUID sessionId, Instant detectedAt) {
            return false;
        }
    }
}

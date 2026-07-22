package com.minduel.identity.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.identity.application.port.PresenceInvalidationPort;
import com.minduel.identity.domain.Session;
import com.minduel.identity.domain.SessionRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LogoutUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-07-19T19:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemorySessions sessions;
    private AtomicInteger presenceInvalidations;
    private LogoutUseCase useCase;
    private UUID accountId;
    private UUID sessionId;

    @BeforeEach
    void setUp() {
        sessions = new InMemorySessions();
        presenceInvalidations = new AtomicInteger();
        accountId = UUID.randomUUID();
        sessionId = UUID.randomUUID();
        sessions.issue(Session.issue(
                sessionId,
                accountId,
                UUID.randomUUID(),
                UUID.randomUUID(),
                new byte[] {1},
                NOW.minusSeconds(10),
                NOW.plusSeconds(1000)));
        PresenceInvalidationPort presence = (a, s) -> presenceInvalidations.incrementAndGet();
        useCase = new LogoutUseCase(sessions, presence, CLOCK);
    }

    @Test
    void revokesOwnedSessionAndInvalidatesPresence() {
        LogoutResult result = useCase.logout(
                new LogoutCommand(sessionId, "idempotency-key-50"),
                new ActorContext(UUID.randomUUID(), Optional.of(accountId), "ip"));
        assertTrue(result.loggedOut());
        assertTrue(sessions.byId.get(sessionId).isRevoked());
        assertEquals(1, presenceInvalidations.get());
    }

    @Test
    void idempotentWhenAlreadyMissingAndForbidsOtherAccounts() {
        assertTrue(useCase.logout(
                        new LogoutCommand(UUID.randomUUID(), "idempotency-key-51"),
                        new ActorContext(UUID.randomUUID(), Optional.of(accountId), "ip"))
                .loggedOut());
        assertEquals(1, presenceInvalidations.get());

        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.logout(
                        new LogoutCommand(sessionId, "idempotency-key-52"),
                        new ActorContext(UUID.randomUUID(), Optional.of(UUID.randomUUID()), "ip")));
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.logout(
                        new LogoutCommand(sessionId, "idempotency-key-53"),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "ip")));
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

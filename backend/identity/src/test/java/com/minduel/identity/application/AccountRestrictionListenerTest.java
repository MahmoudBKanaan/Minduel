package com.minduel.identity.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.identity.application.port.LiveEligibilityRevocationPort;
import com.minduel.identity.application.port.PresenceInvalidationPort;
import com.minduel.identity.domain.Account;
import com.minduel.identity.domain.AccountStatus;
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

class AccountRestrictionListenerTest {

    private static final Instant NOW = Instant.parse("2026-07-20T01:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemorySessions sessions;
    private AtomicInteger eligibilityRevocations;
    private AtomicInteger presenceInvalidations;
    private AccountRestrictionListener listener;
    private UUID accountId;

    @BeforeEach
    void setUp() {
        sessions = new InMemorySessions();
        eligibilityRevocations = new AtomicInteger();
        presenceInvalidations = new AtomicInteger();
        accountId = UUID.randomUUID();
        sessions.issue(Session.issue(
                UUID.randomUUID(),
                accountId,
                UUID.randomUUID(),
                UUID.randomUUID(),
                new byte[] {1},
                NOW.minusSeconds(10),
                NOW.plusSeconds(1000)));
        sessions.issue(Session.issue(
                UUID.randomUUID(),
                accountId,
                UUID.randomUUID(),
                UUID.randomUUID(),
                new byte[] {2},
                NOW.minusSeconds(5),
                NOW.plusSeconds(1000)));
        LiveEligibilityRevocationPort live = id -> eligibilityRevocations.incrementAndGet();
        PresenceInvalidationPort presence = (a, s) -> presenceInvalidations.incrementAndGet();
        listener = new AccountRestrictionListener(sessions, live, presence, CLOCK);
    }

    @Test
    void revokesSessionsAndLiveEligibilityOnSuspendedBannedDeletionPendingDeleted() {
        Account active = Account.active(accountId, NOW.minusSeconds(100));
        for (AccountStatus status : List.of(
                AccountStatus.SUSPENDED,
                AccountStatus.BANNED,
                AccountStatus.DELETION_PENDING,
                AccountStatus.DELETED)) {
            sessions.resetRevocations();
            eligibilityRevocations.set(0);
            presenceInvalidations.set(0);
            sessions.reseedActive(accountId, 2);

            Account updated =
                    switch (status) {
                        case SUSPENDED -> active.suspend(NOW);
                        case BANNED -> active.ban(NOW);
                        case DELETION_PENDING -> active.requestDeletion(NOW);
                        case DELETED -> active.requestDeletion(NOW).completeDeletion(NOW);
                        default -> active;
                    };

            var result = listener.onAccountStatusChanged(active, updated);
            assertTrue(result.applied());
            assertEquals(2, result.sessionsRevoked());
            assertEquals(1, eligibilityRevocations.get());
            assertEquals(2, presenceInvalidations.get());
        }
    }

    @Test
    void doesNotApplyForActiveOrRestricted() {
        Account active = Account.active(accountId, NOW);
        assertFalse(listener.onAccountStatusChanged(null, active).applied());
        Account restricted = active.restrict(NOW);
        assertFalse(listener.onAccountStatusChanged(active, restricted).applied());
        assertEquals(0, eligibilityRevocations.get());
    }

    static final class InMemorySessions implements SessionRepository {
        final Map<UUID, Session> byId = new ConcurrentHashMap<>();

        void reseedActive(UUID accountId, int count) {
            byId.clear();
            for (int i = 0; i < count; i++) {
                issue(Session.issue(
                        UUID.randomUUID(),
                        accountId,
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        new byte[] {(byte) i},
                        NOW.minusSeconds(10),
                        NOW.plusSeconds(1000)));
            }
        }

        void resetRevocations() {
            // no-op; reseed replaces state
        }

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
            return byId.values().stream()
                    .filter(s -> s.accountId().equals(accountId) && s.isActive(activeAfter))
                    .toList();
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
            int n = 0;
            for (Session s : new ArrayList<>(byId.values())) {
                if (s.accountId().equals(accountId) && !s.isRevoked()) {
                    byId.put(s.id(), s.revoke(revokedAt));
                    n++;
                }
            }
            return n;
        }

        @Override
        public boolean markReuseDetected(UUID sessionId, Instant detectedAt) {
            return false;
        }
    }
}

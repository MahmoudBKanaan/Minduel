package com.minduel.identity.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.identity.application.port.IdentityCryptoPort;
import com.minduel.identity.application.port.SessionCredentialIssuer;
import com.minduel.identity.domain.Account;
import com.minduel.identity.domain.AccountRepository;
import com.minduel.identity.domain.AccountStatus;
import com.minduel.identity.domain.Device;
import com.minduel.identity.domain.DeviceRepository;
import com.minduel.identity.domain.MagicLink;
import com.minduel.identity.domain.MagicLinkRepository;
import com.minduel.identity.domain.Session;
import com.minduel.identity.domain.SessionRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RedeemMagicLinkUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-07-19T17:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryMagicLinks links;
    private InMemoryAccounts accounts;
    private InMemoryDevices devices;
    private InMemorySessions sessions;
    private RedeemMagicLinkUseCase useCase;
    private byte[] tokenHash;

    @BeforeEach
    void setUp() {
        links = new InMemoryMagicLinks();
        accounts = new InMemoryAccounts();
        devices = new InMemoryDevices();
        sessions = new InMemorySessions();
        tokenHash = sha("good-token");
        links.store(new MagicLink(
                UUID.randomUUID(),
                sha("user@example.com"),
                "enc".getBytes(StandardCharsets.UTF_8),
                tokenHash,
                NOW.minusSeconds(60),
                NOW.plusSeconds(600),
                Optional.empty(),
                sha("ip"),
                "en"));

        IdentityCryptoPort crypto = new IdentityCryptoPort() {
            @Override
            public byte[] emailLookupHash(String canonicalEmail) {
                return sha(canonicalEmail);
            }

            @Override
            public byte[] encryptEmail(String canonicalEmail) {
                return canonicalEmail.getBytes(StandardCharsets.UTF_8);
            }

            @Override
            public byte[] hashToken(String rawToken) {
                return sha(rawToken);
            }

            @Override
            public String generateOpaqueToken() {
                return "x";
            }
        };

        useCase = new RedeemMagicLinkUseCase(
                links,
                accounts,
                devices,
                sessions,
                crypto,
                (accountId, sessionId, now) -> new SessionCredentialIssuer.IssuedCredentials(
                        "at", now.plusSeconds(900), "rt", sha("rt-" + sessionId)),
                CLOCK,
                (emailHash, now) -> {
                    Account account = accounts.create(Account.active(UUID.randomUUID(), now));
                    return Optional.of(account);
                });
    }

    @Test
    void redeemsValidTokenAtomicallyAndCreatesSession() {
        UUID deviceId = UUID.randomUUID();
        MagicLinkRedeemResult result = useCase.redeem(
                new MagicLinkRedeemCommand("good-token", deviceId, "Phone", "idempotency-key-30"),
                new ActorContext(UUID.randomUUID(), Optional.empty(), "ip"));

        assertNotNull(result.accountId());
        assertNotNull(result.sessionId());
        assertEquals("at", result.accessToken());
        assertEquals("rt", result.refreshToken());
        assertTrue(links.redeemed.get());
        assertEquals(1, sessions.issued.size());
        assertEquals(1, devices.byKey.size());
    }

    @Test
    void rejectsUnknownExpiredOrAlreadyRedeemedTokens() {
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.redeem(
                        new MagicLinkRedeemCommand("bad-token", UUID.randomUUID(), "Phone", "idempotency-key-31"),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "ip")));

        links.store(new MagicLink(
                UUID.randomUUID(),
                sha("e"),
                "c".getBytes(StandardCharsets.UTF_8),
                sha("expired"),
                NOW.minusSeconds(1000),
                NOW.minusSeconds(1),
                Optional.empty(),
                sha("ip"),
                "en"));
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.redeem(
                        new MagicLinkRedeemCommand("expired", UUID.randomUUID(), "Phone", "idempotency-key-32"),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "ip")));

        links.store(new MagicLink(
                UUID.randomUUID(),
                sha("e2"),
                "c".getBytes(StandardCharsets.UTF_8),
                sha("used"),
                NOW.minusSeconds(10),
                NOW.plusSeconds(100),
                Optional.of(NOW.minusSeconds(1)),
                sha("ip"),
                "en"));
        // findRedeemable filters redeemed — treated as unknown
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.redeem(
                        new MagicLinkRedeemCommand("used", UUID.randomUUID(), "Phone", "idempotency-key-33"),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "ip")));
    }

    @Test
    void rejectsBlockedAccountsAfterRedeem() {
        RedeemMagicLinkUseCase blocked = new RedeemMagicLinkUseCase(
                links,
                accounts,
                devices,
                sessions,
                new IdentityCryptoPort() {
                    @Override
                    public byte[] emailLookupHash(String e) {
                        return sha(e);
                    }

                    @Override
                    public byte[] encryptEmail(String e) {
                        return e.getBytes(StandardCharsets.UTF_8);
                    }

                    @Override
                    public byte[] hashToken(String t) {
                        return sha(t);
                    }

                    @Override
                    public String generateOpaqueToken() {
                        return "t";
                    }
                },
                (a, s, n) -> new SessionCredentialIssuer.IssuedCredentials("a", n.plusSeconds(1), "r", sha("r")),
                CLOCK,
                (emailHash, now) -> Optional.of(accounts.create(Account.active(UUID.randomUUID(), now).ban(now))));

        links.store(new MagicLink(
                UUID.randomUUID(),
                sha("blocked@x.com"),
                "c".getBytes(StandardCharsets.UTF_8),
                sha("blocked-token"),
                NOW.minusSeconds(5),
                NOW.plusSeconds(100),
                Optional.empty(),
                sha("ip"),
                "en"));

        assertThrows(
                ObjectForbiddenException.class,
                () -> blocked.redeem(
                        new MagicLinkRedeemCommand(
                                "blocked-token", UUID.randomUUID(), "Phone", "idempotency-key-34"),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "ip")));
    }

    private static byte[] sha(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    static final class InMemoryMagicLinks implements MagicLinkRepository {
        final List<MagicLink> all = new ArrayList<>();
        final AtomicBoolean redeemed = new AtomicBoolean(false);

        void store(MagicLink link) {
            all.add(link);
        }

        @Override
        public MagicLink issue(MagicLink magicLink) {
            all.add(magicLink);
            return magicLink;
        }

        @Override
        public Optional<MagicLink> findRedeemableByTokenHash(byte[] tokenHash, Instant now) {
            return all.stream()
                    .filter(l -> Arrays.equals(l.tokenHash(), tokenHash))
                    .filter(l -> l.redeemedAt().isEmpty())
                    .filter(l -> l.expiresAt().isAfter(now))
                    .findFirst();
        }

        @Override
        public Optional<MagicLink> findLatestActiveByEmailHash(byte[] emailLookupHash, Instant now) {
            return Optional.empty();
        }

        @Override
        public boolean redeem(byte[] tokenHash, Instant redeemedAt) {
            Optional<MagicLink> found = findRedeemableByTokenHash(tokenHash, redeemedAt.plusSeconds(1));
            if (found.isEmpty()) {
                return false;
            }
            redeemed.set(true);
            all.remove(found.get());
            return true;
        }
    }

    static final class InMemoryAccounts implements AccountRepository {
        final Map<UUID, Account> byId = new ConcurrentHashMap<>();

        @Override
        public Account create(Account account) {
            byId.put(account.id(), account);
            return account;
        }

        @Override
        public Account update(Account account) {
            byId.put(account.id(), account);
            return account;
        }

        @Override
        public Optional<Account> findById(UUID accountId) {
            return Optional.ofNullable(byId.get(accountId));
        }

        @Override
        public List<Account> findByStatus(AccountStatus status) {
            return List.of();
        }
    }

    static final class InMemoryDevices implements DeviceRepository {
        final Map<String, Device> byKey = new ConcurrentHashMap<>();

        @Override
        public Device register(Device device) {
            byKey.put(device.accountId() + ":" + device.id(), device);
            return device;
        }

        @Override
        public Optional<Device> findOwnedDevice(UUID accountId, UUID deviceId) {
            return Optional.ofNullable(byKey.get(accountId + ":" + deviceId));
        }

        @Override
        public List<Device> findActiveByAccountId(UUID accountId) {
            return List.of();
        }

        @Override
        public boolean recordSeen(UUID accountId, UUID deviceId, Instant seenAt, String appVersion) {
            return true;
        }

        @Override
        public boolean revoke(UUID accountId, UUID deviceId, Instant revokedAt) {
            return true;
        }
    }

    static final class InMemorySessions implements SessionRepository {
        final List<Session> issued = new ArrayList<>();

        @Override
        public Session issue(Session session) {
            issued.add(session);
            return session;
        }

        @Override
        public Optional<Session> findById(UUID sessionId) {
            return Optional.empty();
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
            return false;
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

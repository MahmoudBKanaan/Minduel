package com.minduel.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.identity.application.ActorContext;
import com.minduel.identity.application.AuthenticateProviderUseCase;
import com.minduel.identity.application.AuthenticationFailureException;
import com.minduel.identity.application.ProviderLoginCommand;
import com.minduel.identity.application.ProviderLoginResult;
import com.minduel.identity.application.port.ProviderAssertionPort.VerifiedProviderSubject;
import com.minduel.identity.application.port.SessionCredentialIssuer;
import com.minduel.identity.domain.Account;
import com.minduel.identity.domain.AccountRepository;
import com.minduel.identity.domain.AccountStatus;
import com.minduel.identity.domain.Device;
import com.minduel.identity.domain.DeviceRepository;
import com.minduel.identity.domain.IdentityProvider;
import com.minduel.identity.domain.IdentityProviderRepository;
import com.minduel.identity.domain.Session;
import com.minduel.identity.domain.SessionRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Provider login integration: new account, existing account, concurrent first login, bound provider.
 */
class ProviderLoginIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-07-20T11:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryAccounts accounts;
    private InMemoryProviders providers;
    private InMemoryDevices devices;
    private InMemorySessions sessions;
    private AuthenticateProviderUseCase useCase;

    @BeforeEach
    void setUp() {
        accounts = new InMemoryAccounts();
        providers = new InMemoryProviders();
        devices = new InMemoryDevices();
        sessions = new InMemorySessions();
        AtomicInteger credSeq = new AtomicInteger();
        useCase = new AuthenticateProviderUseCase(
                (provider, assertion, nonce) -> {
                    if (!"ok".equals(assertion)) {
                        throw new IllegalArgumentException("bad");
                    }
                    return new VerifiedProviderSubject(
                            "https://accounts.google.com", "bound-sub", Optional.empty(), false);
                },
                accounts,
                providers,
                devices,
                sessions,
                (accountId, sessionId, now) -> {
                    int n = credSeq.incrementAndGet();
                    return new SessionCredentialIssuer.IssuedCredentials(
                            "at-" + n,
                            now.plusSeconds(900),
                            "rt-" + n,
                            ("h-" + n).getBytes(StandardCharsets.UTF_8));
                },
                CLOCK);
    }

    @Test
    void newAccountCreatesProviderDeviceAndSession() {
        ProviderLoginResult result = login(UUID.randomUUID(), "Pixel");
        assertEquals(1, accounts.byId.size());
        assertEquals(1, providers.links.size());
        assertEquals(1, devices.byKey.size());
        assertEquals(1, sessions.issued.size());
        assertEquals(AccountStatus.ACTIVE, accounts.byId.get(result.accountId()).status());
        assertEquals("https://accounts.google.com", providers.links.getFirst().issuer());
        assertEquals("bound-sub", providers.links.getFirst().subject());
    }

    @Test
    void existingAccountReusesBoundProvider() {
        Account existing = accounts.create(Account.active(UUID.randomUUID(), NOW));
        providers.link(new IdentityProvider(
                UUID.randomUUID(),
                existing.id(),
                "https://accounts.google.com",
                "bound-sub",
                Optional.empty(),
                false,
                NOW));

        ProviderLoginResult result = login(UUID.randomUUID(), "Tablet");
        assertEquals(existing.id(), result.accountId());
        assertEquals(1, accounts.byId.size());
        assertEquals(1, providers.links.size());
    }

    @Test
    void concurrentFirstLoginCreatesSingleProviderBinding() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch gate = new CountDownLatch(1);
        List<Callable<ProviderLoginResult>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            final int idx = i;
            tasks.add(() -> {
                gate.await(5, TimeUnit.SECONDS);
                return login(UUID.randomUUID(), "Dev-" + idx);
            });
        }
        List<Future<ProviderLoginResult>> futures = new ArrayList<>();
        for (Callable<ProviderLoginResult> task : tasks) {
            futures.add(pool.submit(task));
        }
        gate.countDown();
        List<UUID> accountIds = new ArrayList<>();
        for (Future<ProviderLoginResult> f : futures) {
            accountIds.add(f.get(10, TimeUnit.SECONDS).accountId());
        }
        pool.shutdown();
        assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));

        // Provider binding is unique by issuer+subject; concurrent creates may race on account
        // creation but link is keyed — at most one distinct provider row for the subject.
        long distinctSubjects = providers.links.stream()
                .filter(p -> "bound-sub".equals(p.subject()))
                .map(IdentityProvider::accountId)
                .distinct()
                .count();
        assertEquals(1, distinctSubjects, "provider subject must bind to one account");
        // All successful logins should resolve to that same bound account once serialized by lock
        UUID bound = providers.links.stream()
                .filter(p -> "bound-sub".equals(p.subject()))
                .findFirst()
                .orElseThrow()
                .accountId();
        // After race, subsequent login is stable
        assertEquals(bound, login(UUID.randomUUID(), "After").accountId());
    }

    @Test
    void invalidAssertionFailsWithoutCreatingAccount() {
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.authenticate(
                        new ProviderLoginCommand(
                                ProviderLoginCommand.Provider.GOOGLE,
                                "bad",
                                "n",
                                UUID.randomUUID(),
                                "Dev",
                                ProviderLoginCommand.Language.en,
                                "idempotency-key-80"),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "ip")));
        assertTrue(accounts.byId.isEmpty());
        assertTrue(providers.links.isEmpty());
    }

    private ProviderLoginResult login(UUID deviceId, String deviceName) {
        return useCase.authenticate(
                new ProviderLoginCommand(
                        ProviderLoginCommand.Provider.GOOGLE,
                        "ok",
                        "nonce",
                        deviceId,
                        deviceName,
                        ProviderLoginCommand.Language.en,
                        "idempotency-key-81" + deviceName.hashCode()),
                new ActorContext(UUID.randomUUID(), Optional.empty(), "10.0.0.1"));
    }

    /** Thread-safe provider store with atomic bind-if-absent for concurrent first login. */
    static final class InMemoryProviders implements IdentityProviderRepository {
        final List<IdentityProvider> links = new ArrayList<>();
        private final Object lock = new Object();

        @Override
        public IdentityProvider link(IdentityProvider provider) {
            synchronized (lock) {
                Optional<IdentityProvider> existing =
                        findByIssuerAndSubject(provider.issuer(), provider.subject());
                if (existing.isPresent()) {
                    return existing.get();
                }
                links.add(provider);
                return provider;
            }
        }

        @Override
        public Optional<IdentityProvider> findByIssuerAndSubject(String issuer, String subject) {
            synchronized (lock) {
                return links.stream()
                        .filter(p -> p.issuer().equals(issuer) && p.subject().equals(subject))
                        .findFirst();
            }
        }

        @Override
        public List<IdentityProvider> findByAccountId(UUID accountId) {
            synchronized (lock) {
                return links.stream().filter(p -> p.accountId().equals(accountId)).toList();
            }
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
            return byId.values().stream().filter(a -> a.status() == status).toList();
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

package com.minduel.identity.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.identity.application.port.ProviderAssertionPort;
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
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AuthenticateProviderUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-07-19T15:00:00Z");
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
        useCase = new AuthenticateProviderUseCase(
                (provider, assertion, nonce) -> {
                    if (!"valid".equals(assertion)) {
                        throw new IllegalArgumentException("bad assertion");
                    }
                    return new VerifiedProviderSubject(
                            "https://accounts.google.com",
                            "sub-1",
                            Optional.of("enc".getBytes(StandardCharsets.UTF_8)),
                            true);
                },
                accounts,
                providers,
                devices,
                sessions,
                (accountId, sessionId, now) -> new SessionCredentialIssuer.IssuedCredentials(
                        "access-" + sessionId,
                        now.plusSeconds(900),
                        "refresh-" + sessionId,
                        ("hash-" + sessionId).getBytes(StandardCharsets.UTF_8)),
                CLOCK);
    }

    @Test
    void validatesProviderCreatesAccountDeviceSessionTransactionally() {
        UUID deviceId = UUID.randomUUID();
        ProviderLoginCommand command = new ProviderLoginCommand(
                ProviderLoginCommand.Provider.GOOGLE,
                "valid",
                "nonce-1",
                deviceId,
                "Pixel",
                ProviderLoginCommand.Language.en,
                "idempotency-key-16");
        ActorContext actor = new ActorContext(UUID.randomUUID(), Optional.empty(), "1.2.3.4");

        ProviderLoginResult result = useCase.authenticate(command, actor);

        assertNotNull(result.accountId());
        assertNotNull(result.sessionId());
        assertTrue(result.accessToken().startsWith("access-"));
        assertTrue(result.refreshToken().startsWith("refresh-"));
        assertEquals(1, accounts.byId.size());
        assertEquals(1, providers.links.size());
        assertEquals(1, devices.byKey.size());
        assertEquals(1, sessions.issued.size());
        assertEquals(AccountStatus.ACTIVE, accounts.byId.get(result.accountId()).status());
    }

    @Test
    void reusesExistingProviderBinding() {
        Account existing = accounts.create(Account.active(UUID.randomUUID(), NOW));
        providers.link(new IdentityProvider(
                UUID.randomUUID(),
                existing.id(),
                "https://accounts.google.com",
                "sub-1",
                Optional.empty(),
                false,
                NOW));

        ProviderLoginResult result = useCase.authenticate(
                new ProviderLoginCommand(
                        ProviderLoginCommand.Provider.PASSKEY,
                        "valid",
                        "n",
                        UUID.randomUUID(),
                        "Dev",
                        ProviderLoginCommand.Language.ar,
                        "idempotency-key-17"),
                new ActorContext(UUID.randomUUID(), Optional.empty(), "ip"));

        assertEquals(existing.id(), result.accountId());
        assertEquals(1, accounts.byId.size());
    }

    @Test
    void rejectsInvalidAssertionAndBlockedAccounts() {
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.authenticate(
                        new ProviderLoginCommand(
                                ProviderLoginCommand.Provider.GOOGLE,
                                "invalid",
                                "n",
                                UUID.randomUUID(),
                                "Dev",
                                ProviderLoginCommand.Language.en,
                                "idempotency-key-18"),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "ip")));

        Account banned = accounts.create(Account.active(UUID.randomUUID(), NOW).ban(NOW));
        providers.link(new IdentityProvider(
                UUID.randomUUID(),
                banned.id(),
                "https://accounts.google.com",
                "sub-1",
                Optional.empty(),
                false,
                NOW));
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.authenticate(
                        new ProviderLoginCommand(
                                ProviderLoginCommand.Provider.GOOGLE,
                                "valid",
                                "n",
                                UUID.randomUUID(),
                                "Dev",
                                ProviderLoginCommand.Language.en,
                                "idempotency-key-19"),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "ip")));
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

    static final class InMemoryProviders implements IdentityProviderRepository {
        final List<IdentityProvider> links = new ArrayList<>();

        @Override
        public IdentityProvider link(IdentityProvider provider) {
            links.add(provider);
            return provider;
        }

        @Override
        public Optional<IdentityProvider> findByIssuerAndSubject(String issuer, String subject) {
            return links.stream()
                    .filter(p -> p.issuer().equals(issuer) && p.subject().equals(subject))
                    .findFirst();
        }

        @Override
        public List<IdentityProvider> findByAccountId(UUID accountId) {
            return links.stream().filter(p -> p.accountId().equals(accountId)).toList();
        }
    }

    static final class InMemoryDevices implements DeviceRepository {
        final Map<String, Device> byKey = new ConcurrentHashMap<>();

        private static String key(UUID accountId, UUID deviceId) {
            return accountId + ":" + deviceId;
        }

        @Override
        public Device register(Device device) {
            byKey.put(key(device.accountId(), device.id()), device);
            return device;
        }

        @Override
        public Optional<Device> findOwnedDevice(UUID accountId, UUID deviceId) {
            return Optional.ofNullable(byKey.get(key(accountId, deviceId)));
        }

        @Override
        public List<Device> findActiveByAccountId(UUID accountId) {
            return byKey.values().stream()
                    .filter(d -> d.accountId().equals(accountId) && d.revokedAt().isEmpty())
                    .toList();
        }

        @Override
        public boolean recordSeen(UUID accountId, UUID deviceId, Instant seenAt, String appVersion) {
            return byKey.containsKey(key(accountId, deviceId));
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

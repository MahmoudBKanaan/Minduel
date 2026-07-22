package com.minduel.identity.application;

import com.minduel.identity.application.port.ProviderAssertionPort;
import com.minduel.identity.application.port.ProviderAssertionPort.VerifiedProviderSubject;
import com.minduel.identity.application.port.SessionCredentialIssuer;
import com.minduel.identity.application.port.SessionCredentialIssuer.IssuedCredentials;
import com.minduel.identity.domain.Account;
import com.minduel.identity.domain.AccountRepository;
import com.minduel.identity.domain.AccountStatus;
import com.minduel.identity.domain.Device;
import com.minduel.identity.domain.DeviceRepository;
import com.minduel.identity.domain.IdentityProvider;
import com.minduel.identity.domain.IdentityProviderRepository;
import com.minduel.identity.domain.Session;
import com.minduel.identity.domain.SessionRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Validates Google or passkey assertions through a provider port, finds or creates the account,
 * enforces account status, creates device/session and returns credentials transactionally.
 */
@Service
public class AuthenticateProviderUseCase {
    public static final Duration DEFAULT_SESSION_TTL = Duration.ofDays(30);
    private static final Map<String, String> DEFAULT_POLICIES = Map.of("terms", "1.0", "privacy", "1.0");

    private final ProviderAssertionPort providerAssertions;
    private final AccountRepository accounts;
    private final IdentityProviderRepository providers;
    private final DeviceRepository devices;
    private final SessionRepository sessions;
    private final SessionCredentialIssuer credentials;
    private final Clock clock;
    private final Duration sessionTtl;

    public AuthenticateProviderUseCase(
            ProviderAssertionPort providerAssertions,
            AccountRepository accounts,
            IdentityProviderRepository providers,
            DeviceRepository devices,
            SessionRepository sessions,
            SessionCredentialIssuer credentials,
            Clock clock) {
        this(
                providerAssertions,
                accounts,
                providers,
                devices,
                sessions,
                credentials,
                clock,
                DEFAULT_SESSION_TTL);
    }

    public AuthenticateProviderUseCase(
            ProviderAssertionPort providerAssertions,
            AccountRepository accounts,
            IdentityProviderRepository providers,
            DeviceRepository devices,
            SessionRepository sessions,
            SessionCredentialIssuer credentials,
            Clock clock,
            Duration sessionTtl) {
        this.providerAssertions = Objects.requireNonNull(providerAssertions);
        this.accounts = Objects.requireNonNull(accounts);
        this.providers = Objects.requireNonNull(providers);
        this.devices = Objects.requireNonNull(devices);
        this.sessions = Objects.requireNonNull(sessions);
        this.credentials = Objects.requireNonNull(credentials);
        this.clock = Objects.requireNonNull(clock);
        this.sessionTtl = Objects.requireNonNull(sessionTtl);
    }

    public ProviderLoginResult authenticate(ProviderLoginCommand command, ActorContext actorContext) {
        if (command == null || actorContext == null || actorContext.correlationId() == null) {
            throw new IllegalArgumentException("Provider login command and actor context are required");
        }
        return authenticateValidated(command, actorContext);
    }

    @Transactional
    public ProviderLoginResult authenticateValidated(
            ProviderLoginCommand command, ActorContext actorContext) {
        VerifiedProviderSubject verified;
        try {
            verified = providerAssertions.verify(command.provider(), command.assertion(), command.nonce());
        } catch (RuntimeException ex) {
            throw new AuthenticationFailureException();
        }
        if (verified == null
                || verified.issuer() == null
                || verified.issuer().isBlank()
                || verified.subject() == null
                || verified.subject().isBlank()) {
            throw new AuthenticationFailureException();
        }

        Instant now = clock.instant();
        Optional<IdentityProvider> existing =
                providers.findByIssuerAndSubject(verified.issuer(), verified.subject());

        Account account;
        if (existing.isPresent()) {
            account = accounts
                    .findById(existing.get().accountId())
                    .orElseThrow(AuthenticationFailureException::new);
        } else {
            account = accounts.create(Account.active(UUID.randomUUID(), now));
            providers.link(new IdentityProvider(
                    UUID.randomUUID(),
                    account.id(),
                    verified.issuer(),
                    verified.subject(),
                    verified.emailCiphertext(),
                    verified.emailVerified(),
                    now));
        }

        enforceAccountStatus(account);

        Device device = devices
                .findOwnedDevice(account.id(), command.deviceId())
                .orElseGet(() -> devices.register(new Device(
                        command.deviceId(),
                        account.id(),
                        command.deviceName(),
                        "UNKNOWN",
                        "1.0.0",
                        "NORMAL",
                        now,
                        now,
                        Optional.empty())));
        if (!device.accountId().equals(account.id())) {
            throw new ObjectForbiddenException();
        }
        devices.recordSeen(account.id(), device.id(), now, "1.0.0");

        UUID sessionId = UUID.randomUUID();
        IssuedCredentials issued = credentials.issue(account.id(), sessionId, now);
        Session session = Session.issue(
                sessionId,
                account.id(),
                device.id(),
                UUID.randomUUID(),
                issued.refreshTokenHash(),
                now,
                now.plus(sessionTtl));
        sessions.issue(session);

        return new ProviderLoginResult(
                account.id(),
                issued.accessToken(),
                issued.accessTokenExpiresAt(),
                issued.refreshToken(),
                session.id(),
                ProviderLoginResult.OnboardingState.REQUIRES_POLICIES,
                DEFAULT_POLICIES);
    }

    private static void enforceAccountStatus(Account account) {
        if (account.isDeleted() || account.status() == AccountStatus.DELETION_PENDING) {
            throw new ObjectForbiddenException();
        }
        if (account.status().isModerationBlock()) {
            throw new ObjectForbiddenException();
        }
    }
}

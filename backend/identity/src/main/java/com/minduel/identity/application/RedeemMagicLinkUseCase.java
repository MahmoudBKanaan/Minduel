package com.minduel.identity.application;

import com.minduel.identity.application.port.IdentityCryptoPort;
import com.minduel.identity.application.port.SessionCredentialIssuer;
import com.minduel.identity.application.port.SessionCredentialIssuer.IssuedCredentials;
import com.minduel.identity.domain.Account;
import com.minduel.identity.domain.AccountRepository;
import com.minduel.identity.domain.AccountStatus;
import com.minduel.identity.domain.Device;
import com.minduel.identity.domain.DeviceRepository;
import com.minduel.identity.domain.MagicLink;
import com.minduel.identity.domain.MagicLinkRepository;
import com.minduel.identity.domain.Session;
import com.minduel.identity.domain.SessionRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Verifies one-time magic-link token hash, expiry and redemption state; atomically redeems and
 * creates a session.
 */
@Service
public class RedeemMagicLinkUseCase {
    public static final Duration DEFAULT_SESSION_TTL = Duration.ofDays(30);

    private final MagicLinkRepository magicLinks;
    private final AccountRepository accounts;
    private final DeviceRepository devices;
    private final SessionRepository sessions;
    private final IdentityCryptoPort crypto;
    private final SessionCredentialIssuer credentials;
    private final Clock clock;
    private final Duration sessionTtl;
    private final AccountResolverByEmail accountResolver;

    public RedeemMagicLinkUseCase(
            MagicLinkRepository magicLinks,
            AccountRepository accounts,
            DeviceRepository devices,
            SessionRepository sessions,
            IdentityCryptoPort crypto,
            SessionCredentialIssuer credentials,
            Clock clock,
            AccountResolverByEmail accountResolver) {
        this(
                magicLinks,
                accounts,
                devices,
                sessions,
                crypto,
                credentials,
                clock,
                accountResolver,
                DEFAULT_SESSION_TTL);
    }

    public RedeemMagicLinkUseCase(
            MagicLinkRepository magicLinks,
            AccountRepository accounts,
            DeviceRepository devices,
            SessionRepository sessions,
            IdentityCryptoPort crypto,
            SessionCredentialIssuer credentials,
            Clock clock,
            AccountResolverByEmail accountResolver,
            Duration sessionTtl) {
        this.magicLinks = Objects.requireNonNull(magicLinks);
        this.accounts = Objects.requireNonNull(accounts);
        this.devices = Objects.requireNonNull(devices);
        this.sessions = Objects.requireNonNull(sessions);
        this.crypto = Objects.requireNonNull(crypto);
        this.credentials = Objects.requireNonNull(credentials);
        this.clock = Objects.requireNonNull(clock);
        this.accountResolver = Objects.requireNonNull(accountResolver);
        this.sessionTtl = Objects.requireNonNull(sessionTtl);
    }

    public MagicLinkRedeemResult redeem(MagicLinkRedeemCommand command, ActorContext actorContext) {
        if (command == null || actorContext == null || actorContext.correlationId() == null) {
            throw new IllegalArgumentException("Magic-link redeem command and actor context are required");
        }
        return redeemValidated(command, actorContext);
    }

    @Transactional
    public MagicLinkRedeemResult redeemValidated(
            MagicLinkRedeemCommand command, ActorContext actorContext) {
        Instant now = clock.instant();
        byte[] tokenHash = crypto.hashToken(command.token());

        MagicLink link = magicLinks
                .findRedeemableByTokenHash(tokenHash, now)
                .orElseThrow(AuthenticationFailureException::new);

        if (link.redeemedAt().isPresent()) {
            throw new AuthenticationFailureException();
        }
        if (!link.expiresAt().isAfter(now)) {
            throw new AuthenticationFailureException();
        }

        boolean redeemed = magicLinks.redeem(tokenHash, now);
        if (!redeemed) {
            // Concurrent redemption lost the race.
            throw new AuthenticationFailureException();
        }

        Account account = accountResolver
                .findOrCreateForEmailHash(link.emailLookupHash(), now)
                .orElseThrow(AuthenticationFailureException::new);

        if (account.isDeleted()
                || account.status() == AccountStatus.DELETION_PENDING
                || account.status().isModerationBlock()) {
            throw new ObjectForbiddenException();
        }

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

        return new MagicLinkRedeemResult(
                account.id(),
                issued.accessToken(),
                issued.accessTokenExpiresAt(),
                issued.refreshToken(),
                session.id(),
                MagicLinkRedeemResult.OnboardingState.REQUIRES_POLICIES);
    }

    /**
     * Resolves account from email lookup hash without exposing raw email. Implementations may create
     * a new ACTIVE account when no mapping exists.
     */
    @FunctionalInterface
    public interface AccountResolverByEmail {
        Optional<Account> findOrCreateForEmailHash(byte[] emailLookupHash, Instant now);
    }
}

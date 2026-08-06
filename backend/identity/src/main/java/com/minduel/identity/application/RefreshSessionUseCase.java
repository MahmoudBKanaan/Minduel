package com.minduel.identity.application;

import com.minduel.identity.application.port.IdentityCryptoPort;
import com.minduel.identity.application.port.SessionCredentialIssuer;
import com.minduel.identity.application.port.SessionCredentialIssuer.IssuedCredentials;
import com.minduel.identity.domain.AccountRepository;
import com.minduel.identity.domain.AccountStatus;
import com.minduel.identity.domain.DeviceRepository;
import com.minduel.identity.domain.Session;
import com.minduel.identity.domain.SessionRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Verifies refresh hash and device binding, rotates the refresh token (storing previous hash), and
 * revokes the entire token family on reuse detection.
 */
@Service
public class RefreshSessionUseCase {
    /** Maximum refresh-session lifetime (KB security); rotation occurs on every successful refresh. */
    public static final Duration DEFAULT_SESSION_TTL = Duration.ofDays(30);

    public static final boolean ROTATE_ON_EVERY_REFRESH = true;

    private final SessionRepository sessions;
    private final DeviceRepository devices;
    private final AccountRepository accounts;
    private final IdentityCryptoPort crypto;
    private final SessionCredentialIssuer credentials;
    private final Clock clock;
    private final Duration sessionTtl;

    @org.springframework.beans.factory.annotation.Autowired
    public RefreshSessionUseCase(
            SessionRepository sessions,
            DeviceRepository devices,
            AccountRepository accounts,
            IdentityCryptoPort crypto,
            SessionCredentialIssuer credentials,
            Clock clock) {
        this(sessions, devices, accounts, crypto, credentials, clock, DEFAULT_SESSION_TTL);
    }

    /** Test-focused constructor retained for isolated domain tests. */
    public RefreshSessionUseCase(
            SessionRepository sessions,
            DeviceRepository devices,
            IdentityCryptoPort crypto,
            SessionCredentialIssuer credentials,
            Clock clock) {
        this(sessions, devices, null, crypto, credentials, clock, DEFAULT_SESSION_TTL);
    }

    public RefreshSessionUseCase(
            SessionRepository sessions,
            DeviceRepository devices,
            IdentityCryptoPort crypto,
            SessionCredentialIssuer credentials,
            Clock clock,
            Duration sessionTtl) {
        this(sessions, devices, null, crypto, credentials, clock, sessionTtl);
    }

    private RefreshSessionUseCase(
            SessionRepository sessions,
            DeviceRepository devices,
            AccountRepository accounts,
            IdentityCryptoPort crypto,
            SessionCredentialIssuer credentials,
            Clock clock,
            Duration sessionTtl) {
        this.sessions = Objects.requireNonNull(sessions);
        this.devices = Objects.requireNonNull(devices);
        this.accounts = accounts;
        this.crypto = Objects.requireNonNull(crypto);
        this.credentials = Objects.requireNonNull(credentials);
        this.clock = Objects.requireNonNull(clock);
        this.sessionTtl = Objects.requireNonNull(sessionTtl);
        if (sessionTtl.compareTo(DEFAULT_SESSION_TTL) > 0) {
            throw new IllegalArgumentException("sessionTtl must be <= 30 days");
        }
    }

    public RefreshSessionResult refresh(RefreshSessionCommand command, ActorContext actorContext) {
        if (command == null || actorContext == null || actorContext.correlationId() == null) {
            throw new IllegalArgumentException("Refresh command and actor context are required");
        }
        return refreshValidated(command, actorContext);
    }

    @Transactional
    public RefreshSessionResult refreshValidated(RefreshSessionCommand command, ActorContext actorContext) {
        Instant now = clock.instant();
        byte[] presentedHash = crypto.hashToken(command.refreshToken());

        Optional<Session> byCurrent = sessions.findByRefreshTokenHash(presentedHash);
        if (byCurrent.isEmpty()) {
            Optional<Session> byPrevious = sessions.findByPreviousRefreshHash(presentedHash);
            if (byPrevious.isPresent()) {
                Session compromised = byPrevious.get();
                sessions.markReuseDetected(compromised.id(), now);
                sessions.revokeFamily(compromised.tokenFamilyId(), now);
                throw new AuthenticationFailureException();
            }
            throw new AuthenticationFailureException();
        }

        Session current = byCurrent.get();
        if (accounts != null) {
            var account = accounts.findById(current.accountId()).orElseThrow(AuthenticationFailureException::new);
            if (account.status() == AccountStatus.SUSPENDED
                    || account.status() == AccountStatus.BANNED
                    || account.status() == AccountStatus.DELETION_PENDING
                    || account.status() == AccountStatus.DELETED) {
                sessions.revokeFamily(current.tokenFamilyId(), now);
                throw new AuthenticationFailureException();
            }
        }
        if (!current.isBoundToDevice(command.deviceId())) {
            throw new AuthenticationFailureException();
        }
        if (devices.findOwnedDevice(current.accountId(), command.deviceId()).isEmpty()) {
            throw new AuthenticationFailureException();
        }
        if (!current.isActive(now)) {
            throw new AuthenticationFailureException();
        }

        IssuedCredentials issued = credentials.issue(current.accountId(), current.id(), now);
        Instant nextExpiry = now.plus(sessionTtl);
        boolean rotated = sessions.rotate(current.id(), presentedHash, issued.refreshTokenHash(), now, nextExpiry);
        if (!rotated) {
            Optional<Session> reused = sessions.findByPreviousRefreshHash(presentedHash);
            if (reused.isPresent()) {
                sessions.markReuseDetected(reused.get().id(), now);
                sessions.revokeFamily(reused.get().tokenFamilyId(), now);
                throw new AuthenticationFailureException();
            }
            throw new StateConflictException();
        }
        devices.recordSeen(current.accountId(), command.deviceId(), now, "1.0.0");

        return new RefreshSessionResult(
                issued.accessToken(), issued.accessTokenExpiresAt(), issued.refreshToken(), current.id());
    }
}

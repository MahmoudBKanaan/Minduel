package com.minduel.administration.security;

import com.minduel.administration.infrastructure.persistence.AdminSessionEntity;
import com.minduel.administration.infrastructure.persistence.SpringDataAdminIdentityRepository;
import com.minduel.administration.infrastructure.persistence.SpringDataAdminSessionRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Issues and validates an admin-only opaque token backed by durable server-side session state. */
public class AdminSessionService {
    private final SpringDataAdminIdentityRepository identities;
    private final SpringDataAdminSessionRepository sessions;
    private final AdminIdentityAssertionVerifier assertions;
    private final Clock clock;
    private final Duration inactivityTimeout;
    private final Duration absoluteTimeout;
    private final Duration stepUpTtl;
    private final SecureRandom random;

    public AdminSessionService(
            SpringDataAdminIdentityRepository identities,
            SpringDataAdminSessionRepository sessions,
            AdminIdentityAssertionVerifier assertions,
            Clock clock,
            Duration inactivityTimeout,
            Duration absoluteTimeout,
            Duration stepUpTtl,
            SecureRandom random) {
        this.identities = identities;
        this.sessions = sessions;
        this.assertions = assertions;
        this.clock = clock;
        this.inactivityTimeout = inactivityTimeout;
        this.absoluteTimeout = absoluteTimeout;
        this.stepUpTtl = stepUpTtl;
        this.random = random;
    }

    @Transactional
    public IssuedSession login(String issuer, String subject, String assertion) {
        var verified = assertions.verify(issuer, subject, assertion);
        var identity = identities
                .findByIssuerAndSubject(verified.issuer(), verified.subject())
                .filter(candidate ->
                        candidate.isActive() && !candidate.getRoles().isEmpty())
                .orElseThrow(() -> new AdminAuthenticationException("administrator identity is not eligible"));
        Instant now = clock.instant();
        String token = newToken();
        Instant expiresAt = now.plus(absoluteTimeout);
        Instant inactivityExpiresAt = minimum(now.plus(inactivityTimeout), expiresAt);
        var session = sessions.save(
                new AdminSessionEntity(UUID.randomUUID(), identity, hash(token), now, inactivityExpiresAt, expiresAt));
        return new IssuedSession(token, view(session, now));
    }

    @Transactional
    public AdminPrincipal authenticate(String token) {
        Instant now = clock.instant();
        var session = sessions.findByTokenHash(hash(token))
                .filter(candidate -> candidate.isActive(now))
                .orElseThrow(() -> new AdminAuthenticationException("admin session is invalid or expired"));
        session.touch(now, inactivityTimeout);
        return principal(session);
    }

    @Transactional
    public AdminSessionView stepUp(AdminPrincipal principal, String issuer, String subject, String assertion) {
        var session = requireCurrent(principal);
        var identity = session.getIdentity();
        var verified = assertions.verify(issuer, subject, assertion);
        if (!identity.getIssuer().equals(verified.issuer())
                || !identity.getSubject().equals(verified.subject())) {
            throw new AdminAuthenticationException("step-up identity does not match the session");
        }
        Instant now = clock.instant();
        session.establishStepUp(now, stepUpTtl);
        return view(session, now);
    }

    @Transactional(readOnly = true)
    public List<AdminSessionView> list(AdminPrincipal principal) {
        Instant now = clock.instant();
        return sessions.findByIdentityIdOrderByCreatedAtDesc(principal.administratorId()).stream()
                .map(session -> view(session, now))
                .toList();
    }

    @Transactional(readOnly = true)
    public AdminSessionView current(AdminPrincipal principal) {
        return view(requireCurrent(principal), clock.instant());
    }

    @Transactional
    public void revoke(AdminPrincipal principal, UUID sessionId) {
        var target = sessions.findById(sessionId)
                .filter(session -> session.getIdentity().getId().equals(principal.administratorId()))
                .orElseThrow(() -> new AdminAuthenticationException("admin session was not found"));
        target.revoke(clock.instant());
    }

    @Transactional
    public void logout(AdminPrincipal principal) {
        requireCurrent(principal).revoke(clock.instant());
    }

    private AdminSessionEntity requireCurrent(AdminPrincipal principal) {
        Instant now = clock.instant();
        return sessions.findById(principal.sessionId())
                .filter(session -> session.getIdentity().getId().equals(principal.administratorId()))
                .filter(session -> session.isActive(now))
                .orElseThrow(() -> new AdminAuthenticationException("admin session is invalid or expired"));
    }

    private AdminPrincipal principal(AdminSessionEntity session) {
        var identity = session.getIdentity();
        return new AdminPrincipal(
                identity.getId(),
                session.getId(),
                identity.getIssuer(),
                identity.getSubject(),
                identity.getDisplayName(),
                identity.getRoles(),
                session.getStepUpExpiresAt());
    }

    private static AdminSessionView view(AdminSessionEntity session, Instant now) {
        var identity = session.getIdentity();
        return new AdminSessionView(
                session.getId(),
                identity.getId(),
                identity.getDisplayName(),
                identity.getRoles(),
                session.getCreatedAt(),
                session.getLastSeenAt(),
                session.getInactivityExpiresAt(),
                session.getExpiresAt(),
                session.getStepUpExpiresAt() != null
                        && session.getStepUpExpiresAt().isAfter(now),
                session.getStepUpExpiresAt(),
                session.getRevokedAt());
    }

    private String newToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String token) {
        if (token == null || token.length() < 43 || token.length() > 512) {
            throw new AdminAuthenticationException("admin session token is malformed");
        }
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private static Instant minimum(Instant first, Instant second) {
        return first.isBefore(second) ? first : second;
    }

    public record IssuedSession(String token, AdminSessionView session) {}
}

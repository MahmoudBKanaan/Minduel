package com.minduel.identity.application;

import com.minduel.identity.application.port.IdentityCryptoPort;
import com.minduel.identity.application.port.IdentityRateLimitPort;
import com.minduel.identity.application.port.MagicLinkNotificationPort;
import com.minduel.identity.domain.MagicLink;
import com.minduel.identity.domain.MagicLinkRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Canonicalises email domain, prevents enumeration, applies IP/email rate limits, stores token hash
 * and sends a localised magic link through the notification port.
 */
@Service
public class RequestMagicLinkUseCase {
    public static final int DEFAULT_COOLDOWN_SECONDS = 60;
    public static final Duration DEFAULT_TOKEN_TTL = Duration.ofMinutes(15);

    private final MagicLinkRepository magicLinks;
    private final IdentityCryptoPort crypto;
    private final IdentityRateLimitPort rateLimits;
    private final MagicLinkNotificationPort notifications;
    private final Clock clock;
    private final Duration tokenTtl;
    private final int cooldownSeconds;

    @org.springframework.beans.factory.annotation.Autowired
    public RequestMagicLinkUseCase(
            MagicLinkRepository magicLinks,
            IdentityCryptoPort crypto,
            IdentityRateLimitPort rateLimits,
            MagicLinkNotificationPort notifications,
            Clock clock) {
        this(magicLinks, crypto, rateLimits, notifications, clock, DEFAULT_TOKEN_TTL, DEFAULT_COOLDOWN_SECONDS);
    }

    public RequestMagicLinkUseCase(
            MagicLinkRepository magicLinks,
            IdentityCryptoPort crypto,
            IdentityRateLimitPort rateLimits,
            MagicLinkNotificationPort notifications,
            Clock clock,
            Duration tokenTtl,
            int cooldownSeconds) {
        this.magicLinks = Objects.requireNonNull(magicLinks);
        this.crypto = Objects.requireNonNull(crypto);
        this.rateLimits = Objects.requireNonNull(rateLimits);
        this.notifications = Objects.requireNonNull(notifications);
        this.clock = Objects.requireNonNull(clock);
        this.tokenTtl = Objects.requireNonNull(tokenTtl);
        this.cooldownSeconds = cooldownSeconds;
    }

    public MagicLinkRequestResult request(MagicLinkRequestCommand command, ActorContext actorContext) {
        if (command == null || actorContext == null || actorContext.correlationId() == null) {
            throw new IllegalArgumentException("Magic-link command and actor context are required");
        }
        return requestValidated(command, actorContext);
    }

    @Transactional
    public MagicLinkRequestResult requestValidated(MagicLinkRequestCommand command, ActorContext actorContext) {
        String canonicalEmail = canonicalizeEmail(command.email());
        String language = command.language().name();
        String clientIp = actorContext.clientAddress() == null ? "unknown" : actorContext.clientAddress();

        // Always return the same accepted shape (no account enumeration).
        boolean allowed = rateLimits.tryAcquireEmailAndIp(canonicalEmail, clientIp);
        if (!allowed) {
            return new MagicLinkRequestResult(true, cooldownSeconds);
        }

        Instant now = clock.instant();
        byte[] emailHash = crypto.emailLookupHash(canonicalEmail);
        Optional<MagicLink> latest = magicLinks.findLatestActiveByEmailHash(emailHash, now);
        if (latest.isPresent()) {
            // Cooldown without revealing existence beyond generic accepted response.
            return new MagicLinkRequestResult(true, cooldownSeconds);
        }

        String rawToken = crypto.generateOpaqueToken();
        byte[] tokenHash = crypto.hashToken(rawToken);
        byte[] emailCipher = crypto.encryptEmail(canonicalEmail);
        byte[] ipHash = sha256(clientIp);

        MagicLink link = new MagicLink(
                UUID.randomUUID(),
                emailHash,
                emailCipher,
                tokenHash,
                now,
                now.plus(tokenTtl),
                Optional.empty(),
                ipHash,
                language);
        magicLinks.issue(link);

        // Notification failures must not change the non-enumerating response contract.
        try {
            notifications.sendMagicLink(canonicalEmail, language, rawToken, command.redirectNonce());
        } catch (RuntimeException ignored) {
            // Intentionally swallowed for anti-enumeration; ops observe via metrics/logs elsewhere.
        }

        return new MagicLinkRequestResult(true, cooldownSeconds);
    }

    /**
     * Local-part kept as provided (after command lower-casing); domain is lower-cased and trimmed
     * for IDN-safe canonical comparison.
     */
    static String canonicalizeEmail(String email) {
        String trimmed = email.strip().toLowerCase(Locale.ROOT);
        int at = trimmed.lastIndexOf('@');
        if (at <= 0 || at == trimmed.length() - 1) {
            throw new IllegalArgumentException("email is invalid");
        }
        String local = trimmed.substring(0, at);
        String domain = trimmed.substring(at + 1).toLowerCase(Locale.ROOT);
        return local + "@" + domain;
    }

    private static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}

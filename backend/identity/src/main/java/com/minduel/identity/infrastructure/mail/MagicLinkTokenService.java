package com.minduel.identity.infrastructure.mail;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Generates 256-bit one-time magic-link tokens, builds allow-listed app deep links, and applies a
 * configured expiry window. Only keyed hashes of tokens are suitable for persistence.
 */
public final class MagicLinkTokenService {
    public static final int TOKEN_BYTES = 32; // 256-bit
    public static final Duration DEFAULT_TTL = Duration.ofMinutes(15);
    public static final String DEFAULT_SCHEME = "minduel";
    public static final String DEFAULT_HOST = "auth";
    public static final String DEFAULT_PATH = "/magic-link";

    private static final Pattern SAFE_NONCE = Pattern.compile("^[A-Za-z0-9._~-]{1,256}$");

    private final byte[] hmacKey;
    private final Set<String> allowedSchemes;
    private final Set<String> allowedHosts;
    private final String path;
    private final Duration ttl;
    private final Clock clock;
    private final SecureRandom secureRandom;

    public MagicLinkTokenService(byte[] hmacKey) {
        this(
                hmacKey,
                Set.of(DEFAULT_SCHEME),
                Set.of(DEFAULT_HOST),
                DEFAULT_PATH,
                DEFAULT_TTL,
                Clock.systemUTC(),
                new SecureRandom());
    }

    public MagicLinkTokenService(
            byte[] hmacKey,
            Set<String> allowedSchemes,
            Set<String> allowedHosts,
            String path,
            Duration ttl,
            Clock clock,
            SecureRandom secureRandom) {
        Objects.requireNonNull(hmacKey, "hmacKey");
        if (hmacKey.length < 32) {
            throw new IllegalArgumentException("hmacKey must be at least 32 bytes");
        }
        this.hmacKey = hmacKey.clone();
        if (allowedSchemes == null || allowedSchemes.isEmpty()) {
            throw new IllegalArgumentException("allowedSchemes required");
        }
        if (allowedHosts == null || allowedHosts.isEmpty()) {
            throw new IllegalArgumentException("allowedHosts required");
        }
        this.allowedSchemes = Set.copyOf(allowedSchemes);
        this.allowedHosts = Set.copyOf(allowedHosts);
        this.path = normalizePath(path);
        this.ttl = Objects.requireNonNull(ttl, "ttl");
        if (ttl.isZero() || ttl.isNegative() || ttl.compareTo(Duration.ofHours(2)) > 0) {
            throw new IllegalArgumentException("magic link TTL must be in (0, 2h]");
        }
        this.clock = Objects.requireNonNull(clock, "clock");
        this.secureRandom = Objects.requireNonNull(secureRandom, "secureRandom");
    }

    public IssuedMagicLink issue(String language, String redirectNonce) {
        Objects.requireNonNull(language, "language");
        String lang = language.trim().toLowerCase(Locale.ROOT);
        if (!lang.equals("en") && !lang.equals("ar")) {
            throw new IllegalArgumentException("language must be en or ar");
        }
        String nonce = Objects.requireNonNull(redirectNonce, "redirectNonce").strip();
        if (!SAFE_NONCE.matcher(nonce).matches()) {
            throw new IllegalArgumentException("redirectNonce contains unsupported characters");
        }

        byte[] raw = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(raw);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        Instant now = clock.instant();
        Instant expiresAt = now.plus(ttl);
        byte[] tokenHash = hashToken(token);
        String link = buildAppLink(token, lang, nonce);
        return new IssuedMagicLink(token, tokenHash, link, expiresAt, now);
    }

    /** Builds an allow-listed deep link: {@code scheme://host/path?token=...&lang=...&nonce=...}. */
    public String buildAppLink(String token, String language, String redirectNonce) {
        Objects.requireNonNull(token, "token");
        String scheme = DEFAULT_SCHEME;
        String host = DEFAULT_HOST;
        // Use first configured scheme/host that is allow-listed (deterministic order not required).
        scheme = allowedSchemes.iterator().next();
        host = allowedHosts.iterator().next();
        if (!allowedSchemes.contains(scheme) || !allowedHosts.contains(host)) {
            throw new IllegalStateException("link target is not allow-listed");
        }
        StringBuilder uri = new StringBuilder();
        uri.append(scheme)
                .append("://")
                .append(host)
                .append(path)
                .append("?token=")
                .append(url(token))
                .append("&lang=")
                .append(url(language))
                .append("&nonce=")
                .append(url(redirectNonce));
        URI parsed = URI.create(uri.toString());
        if (!allowedSchemes.contains(parsed.getScheme())
                || !allowedHosts.contains(parsed.getHost() == null ? host : parsed.getHost())) {
            throw new IllegalStateException("constructed link failed allow-list validation");
        }
        return parsed.toString();
    }

    public byte[] hashToken(String rawToken) {
        Objects.requireNonNull(rawToken, "rawToken");
        return hmac(rawToken.getBytes(StandardCharsets.US_ASCII));
    }

    public boolean matches(String rawToken, byte[] storedHash) {
        return MessageDigest.isEqual(hashToken(rawToken), storedHash);
    }

    public boolean isExpired(Instant expiresAt) {
        Objects.requireNonNull(expiresAt, "expiresAt");
        return !clock.instant().isBefore(expiresAt);
    }

    public Duration ttl() {
        return ttl;
    }

    private byte[] hmac(byte[] message) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(hmacKey, "HmacSHA256"));
            return mac.doFinal(message);
        } catch (Exception ex) {
            throw new IllegalStateException("HMAC-SHA256 unavailable", ex);
        }
    }

    private static String normalizePath(String path) {
        Objects.requireNonNull(path, "path");
        String p = path.trim();
        if (!p.startsWith("/")) {
            p = "/" + p;
        }
        if (p.contains("://") || p.contains("..")) {
            throw new IllegalArgumentException("path is not allow-listed safe");
        }
        return p;
    }

    private static String url(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    public record IssuedMagicLink(
            String token, byte[] tokenHash, String appLink, Instant expiresAt, Instant issuedAt) {
        public IssuedMagicLink {
            Objects.requireNonNull(token, "token");
            Objects.requireNonNull(tokenHash, "tokenHash");
            Objects.requireNonNull(appLink, "appLink");
            Objects.requireNonNull(expiresAt, "expiresAt");
            Objects.requireNonNull(issuedAt, "issuedAt");
            tokenHash = tokenHash.clone();
            if (!expiresAt.isAfter(issuedAt)) {
                throw new IllegalArgumentException("expiresAt must be after issuedAt");
            }
        }

        @Override
        public byte[] tokenHash() {
            return tokenHash.clone();
        }
    }
}

package com.minduel.identity.infrastructure.token;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Issues short-lived signed access tokens containing account, session, audience, issuer,
 * issued/expiry and token ID (KB identity session model).
 *
 * <p>Compact format: {@code v1.&lt;base64url(payload)&gt;.&lt;base64url(hmac-sha256)&gt;}
 */
public final class AccessTokenService {
    public static final String VERSION = "v1";
    /** Production maximum / default access-token lifetime (KB security). */
    public static final Duration DEFAULT_TTL = Duration.ofMinutes(10);
    public static final Duration MAX_TTL = Duration.ofMinutes(10);
    public static final String DEFAULT_ISSUER = "https://api.minduel.app";
    public static final String DEFAULT_AUDIENCE = "minduel-android";

    private final byte[] signingKey;
    private final String issuer;
    private final String audience;
    private final Duration ttl;
    private final Clock clock;

    public AccessTokenService(byte[] signingKey) {
        this(signingKey, DEFAULT_ISSUER, DEFAULT_AUDIENCE, DEFAULT_TTL, Clock.systemUTC());
    }

    public AccessTokenService(
            byte[] signingKey, String issuer, String audience, Duration ttl, Clock clock) {
        Objects.requireNonNull(signingKey, "signingKey");
        if (signingKey.length < 32) {
            throw new IllegalArgumentException("signingKey must be at least 32 bytes");
        }
        this.signingKey = signingKey.clone();
        this.issuer = requireNonBlank(issuer, "issuer");
        this.audience = requireNonBlank(audience, "audience");
        this.ttl = Objects.requireNonNull(ttl, "ttl");
        if (ttl.isZero() || ttl.isNegative() || ttl.compareTo(MAX_TTL) > 0) {
            throw new IllegalArgumentException("access token TTL must be in (0, 10m]");
        }
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public IssuedAccessToken issue(UUID accountId, UUID sessionId) {
        return issue(accountId, sessionId, clock.instant());
    }

    public IssuedAccessToken issue(UUID accountId, UUID sessionId, Instant now) {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(now, "now");
        Instant exp = now.plus(ttl);
        UUID jti = UUID.randomUUID();
        Map<String, String> claims = new LinkedHashMap<>();
        claims.put("iss", issuer);
        claims.put("aud", audience);
        claims.put("sub", accountId.toString());
        claims.put("sid", sessionId.toString());
        claims.put("jti", jti.toString());
        claims.put("iat", Long.toString(now.getEpochSecond()));
        claims.put("exp", Long.toString(exp.getEpochSecond()));
        String payload = toCanonicalJson(claims);
        String body = b64(payload.getBytes(StandardCharsets.UTF_8));
        String sig = b64(hmac(body.getBytes(StandardCharsets.US_ASCII)));
        String token = VERSION + "." + body + "." + sig;
        return new IssuedAccessToken(token, exp, jti, accountId, sessionId);
    }

    /**
     * Verifies signature, audience, issuer and time window; returns claims. Does not perform
     * session-store revocation checks.
     */
    public AccessTokenClaims verify(String token) {
        Objects.requireNonNull(token, "token");
        String[] parts = token.split("\\.", 3);
        if (parts.length != 3 || !VERSION.equals(parts[0])) {
            throw new TokenException("invalid access token format");
        }
        byte[] expected = hmac(parts[1].getBytes(StandardCharsets.US_ASCII));
        byte[] actual;
        try {
            actual = Base64.getUrlDecoder().decode(pad(parts[2]));
        } catch (IllegalArgumentException ex) {
            throw new TokenException("invalid access token signature encoding", ex);
        }
        if (!MessageDigest.isEqual(expected, actual)) {
            throw new TokenException("invalid access token signature");
        }
        String json;
        try {
            json = new String(Base64.getUrlDecoder().decode(pad(parts[1])), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            throw new TokenException("invalid access token payload", ex);
        }
        Map<String, String> claims = fromCanonicalJson(json);
        if (!issuer.equals(claims.get("iss"))) {
            throw new TokenException("invalid issuer");
        }
        if (!audience.equals(claims.get("aud"))) {
            throw new TokenException("invalid audience");
        }
        Instant now = clock.instant();
        Instant iat = Instant.ofEpochSecond(Long.parseLong(claims.get("iat")));
        Instant exp = Instant.ofEpochSecond(Long.parseLong(claims.get("exp")));
        if (now.isAfter(exp)) {
            throw new TokenException("access token expired");
        }
        if (iat.isAfter(now.plusSeconds(60))) {
            throw new TokenException("access token not yet valid");
        }
        return new AccessTokenClaims(
                UUID.fromString(claims.get("sub")),
                UUID.fromString(claims.get("sid")),
                UUID.fromString(claims.get("jti")),
                claims.get("iss"),
                claims.get("aud"),
                iat,
                exp);
    }

    public Duration ttl() {
        return ttl;
    }

    public String issuer() {
        return issuer;
    }

    public String audience() {
        return audience;
    }

    private byte[] hmac(byte[] message) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(signingKey, "HmacSHA256"));
            return mac.doFinal(message);
        } catch (Exception ex) {
            throw new IllegalStateException("HMAC-SHA256 unavailable", ex);
        }
    }

    private static String toCanonicalJson(Map<String, String> claims) {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, String> e : claims.entrySet()) {
            if (!first) {
                sb.append(',');
            }
            first = false;
            sb.append('"')
                    .append(e.getKey())
                    .append("\":\"")
                    .append(escape(e.getValue()))
                    .append('"');
        }
        return sb.append('}').toString();
    }

    private static Map<String, String> fromCanonicalJson(String json) {
        Map<String, String> map = new LinkedHashMap<>();
        for (String key : new String[] {"iss", "aud", "sub", "sid", "jti", "iat", "exp"}) {
            map.put(key, extract(json, key));
        }
        return map;
    }

    private static String extract(String json, String field) {
        String needle = "\"" + field + "\":\"";
        int start = json.indexOf(needle);
        if (start < 0) {
            throw new TokenException("missing claim: " + field);
        }
        start += needle.length();
        int end = json.indexOf('"', start);
        if (end < 0) {
            throw new TokenException("unterminated claim: " + field);
        }
        return json.substring(start, end);
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String b64(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String pad(String b64) {
        int mod = b64.length() % 4;
        return mod == 0 ? b64 : b64 + "====".substring(mod);
    }

    private static String requireNonBlank(String value, String name) {
        Objects.requireNonNull(value, name);
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return trimmed;
    }

    public record IssuedAccessToken(
            String token, Instant expiresAt, UUID tokenId, UUID accountId, UUID sessionId) {}

    public record AccessTokenClaims(
            UUID accountId,
            UUID sessionId,
            UUID tokenId,
            String issuer,
            String audience,
            Instant issuedAt,
            Instant expiresAt) {}

    public static final class TokenException extends RuntimeException {
        public TokenException(String message) {
            super(message);
        }

        public TokenException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}

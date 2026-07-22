package com.minduel.common.pagination;

import com.minduel.common.security.HashingService;
import com.minduel.common.time.TimeProvider;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Objects;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Signs and verifies opaque pagination cursors (KB: cursor-based pagination). Payload includes sort
 * key, direction, filter hash and expiry; MAC prevents tampering.
 *
 * <p>Format: {@code v1.<base64url(payloadJson)>.<base64url(hmacSha256)>}
 */
public final class CursorCodec {
    public static final String VERSION = "v1";
    public static final String DIRECTION_ASC = "asc";
    public static final String DIRECTION_DESC = "desc";
    public static final Duration DEFAULT_TTL = Duration.ofHours(1);

    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64D = Base64.getUrlDecoder();

    private final byte[] hmacKey;
    private final TimeProvider timeProvider;
    private final Duration defaultTtl;

    public CursorCodec(byte[] hmacKey, TimeProvider timeProvider) {
        this(hmacKey, timeProvider, DEFAULT_TTL);
    }

    public CursorCodec(byte[] hmacKey, TimeProvider timeProvider, Duration defaultTtl) {
        Objects.requireNonNull(hmacKey, "hmacKey");
        if (hmacKey.length < 32) {
            throw new IllegalArgumentException("hmacKey must be at least 32 bytes");
        }
        this.hmacKey = hmacKey.clone();
        this.timeProvider = Objects.requireNonNull(timeProvider, "timeProvider");
        this.defaultTtl = Objects.requireNonNull(defaultTtl, "defaultTtl");
        if (defaultTtl.isZero() || defaultTtl.isNegative()) {
            throw new IllegalArgumentException("defaultTtl must be positive");
        }
    }

    public String encode(CursorPayload payload) {
        Objects.requireNonNull(payload, "payload");
        payload.validate();
        String json = payload.toCanonicalJson();
        String body = B64.encodeToString(json.getBytes(StandardCharsets.UTF_8));
        String sig = B64.encodeToString(hmac(body.getBytes(StandardCharsets.US_ASCII)));
        return VERSION + "." + body + "." + sig;
    }

    public String encode(String sortKey, String direction, String filterHash) {
        Instant expiresAt = timeProvider.now().plus(defaultTtl);
        return encode(new CursorPayload(sortKey, direction, filterHash, expiresAt));
    }

    /**
     * Verifies signature, expiry and optional filter-hash match, then returns the payload.
     *
     * @param expectedFilterHash when non-null, must equal the cursor's filter hash
     */
    public CursorPayload decode(String cursor, String expectedFilterHash) {
        Objects.requireNonNull(cursor, "cursor");
        String[] parts = cursor.split("\\.", 3);
        if (parts.length != 3 || !VERSION.equals(parts[0])) {
            throw new CursorException("invalid cursor format");
        }
        String body = parts[1];
        String sig = parts[2];
        byte[] expectedSig = hmac(body.getBytes(StandardCharsets.US_ASCII));
        byte[] actualSig;
        try {
            actualSig = B64D.decode(sig);
        } catch (IllegalArgumentException ex) {
            throw new CursorException("invalid cursor signature encoding", ex);
        }
        if (!MessageDigest.isEqual(expectedSig, actualSig)) {
            throw new CursorException("cursor tampered or invalid signature");
        }
        final String json;
        try {
            json = new String(B64D.decode(body), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            throw new CursorException("invalid cursor payload encoding", ex);
        }
        CursorPayload payload = CursorPayload.fromCanonicalJson(json);
        payload.validate();
        if (timeProvider.now().isAfter(payload.expiresAt())) {
            throw new CursorException("cursor expired");
        }
        if (expectedFilterHash != null
                && !HashingService.constantTimeEquals(expectedFilterHash, payload.filterHash())) {
            throw new CursorException("cursor filter hash mismatch");
        }
        return payload;
    }

    /** Stable SHA-256 hex hash of a canonical filter description (UTF-8). */
    public static String filterHash(String canonicalFilter) {
        Objects.requireNonNull(canonicalFilter, "canonicalFilter");
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of()
                    .formatHex(digest.digest(canonicalFilter.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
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

    public record CursorPayload(
            String sortKey, String direction, String filterHash, Instant expiresAt) {
        public CursorPayload {
            Objects.requireNonNull(sortKey, "sortKey");
            Objects.requireNonNull(direction, "direction");
            Objects.requireNonNull(filterHash, "filterHash");
            Objects.requireNonNull(expiresAt, "expiresAt");
        }

        void validate() {
            if (sortKey.isBlank() || sortKey.length() > 256) {
                throw new CursorException("sortKey must be 1..256 characters");
            }
            String dir = direction.toLowerCase(Locale.ROOT);
            if (!DIRECTION_ASC.equals(dir) && !DIRECTION_DESC.equals(dir)) {
                throw new CursorException("direction must be asc or desc");
            }
            if (!filterHash.matches("^[a-f0-9]{64}$")) {
                throw new CursorException("filterHash must be sha-256 hex");
            }
        }

        public String normalizedDirection() {
            return direction.toLowerCase(Locale.ROOT);
        }

        String toCanonicalJson() {
            // Fixed field order for stable signatures.
            return "{\"sortKey\":"
                    + jsonString(sortKey)
                    + ",\"direction\":"
                    + jsonString(normalizedDirection())
                    + ",\"filterHash\":"
                    + jsonString(filterHash)
                    + ",\"expiresAt\":"
                    + jsonString(expiresAt.toString())
                    + "}";
        }

        static CursorPayload fromCanonicalJson(String json) {
            // Minimal strict parse of the fixed-shape JSON we emit (no general JSON parser dependency
            // in the hot path beyond string fields).
            String sortKey = extract(json, "sortKey");
            String direction = extract(json, "direction");
            String filterHash = extract(json, "filterHash");
            String expiresAt = extract(json, "expiresAt");
            return new CursorPayload(sortKey, direction, filterHash, Instant.parse(expiresAt));
        }

        private static String extract(String json, String field) {
            String needle = "\"" + field + "\":\"";
            int start = json.indexOf(needle);
            if (start < 0) {
                throw new CursorException("missing cursor field: " + field);
            }
            start += needle.length();
            StringBuilder sb = new StringBuilder();
            for (int i = start; i < json.length(); i++) {
                char c = json.charAt(i);
                if (c == '\\') {
                    if (i + 1 >= json.length()) {
                        throw new CursorException("invalid escape in cursor");
                    }
                    char n = json.charAt(++i);
                    sb.append(
                            switch (n) {
                                case '"', '\\', '/' -> n;
                                case 'n' -> '\n';
                                case 'r' -> '\r';
                                case 't' -> '\t';
                                default -> throw new CursorException("invalid escape in cursor");
                            });
                } else if (c == '"') {
                    return sb.toString();
                } else {
                    sb.append(c);
                }
            }
            throw new CursorException("unterminated cursor field: " + field);
        }

        private static String jsonString(String value) {
            StringBuilder sb = new StringBuilder("\"");
            for (int i = 0; i < value.length(); i++) {
                char c = value.charAt(i);
                switch (c) {
                    case '"' -> sb.append("\\\"");
                    case '\\' -> sb.append("\\\\");
                    case '\n' -> sb.append("\\n");
                    case '\r' -> sb.append("\\r");
                    case '\t' -> sb.append("\\t");
                    default -> {
                        if (c < 0x20) {
                            sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                        } else {
                            sb.append(c);
                        }
                    }
                }
            }
            return sb.append('"').toString();
        }
    }

    public static final class CursorException extends RuntimeException {
        public CursorException(String message) {
            super(message);
        }

        public CursorException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}

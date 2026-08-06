package com.minduel.identity.infrastructure.provider;

import com.minduel.identity.application.ProviderLoginCommand;
import com.minduel.identity.application.port.ProviderAssertionPort.VerifiedProviderSubject;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** HMAC-authenticated local-only provider for deterministic offline development and tests. */
public final class LocalProviderAssertionVerifier implements ProviderAssertionVerifier {
    public static final String ISSUER = "minduel-local-test-provider";
    private static final String VERSION = "v1";
    private static final Duration MAX_LIFETIME = Duration.ofMinutes(5);
    private final SecretKeySpec key;
    private final Clock clock;

    public LocalProviderAssertionVerifier(byte[] key, Clock clock) {
        if (key == null || key.length < 32) {
            throw new IllegalArgumentException("local provider key must contain at least 32 bytes");
        }
        this.key = new SecretKeySpec(key.clone(), "HmacSHA256");
        this.clock = java.util.Objects.requireNonNull(clock, "clock");
    }

    @Override
    public ProviderLoginCommand.Provider provider() {
        return ProviderLoginCommand.Provider.LOCAL;
    }

    public String issue(String subject, String nonce) {
        String canonicalSubject = requireBounded(subject, 128, "subject");
        String canonicalNonce = requireBounded(nonce, 256, "nonce");
        long expiresAt = clock.instant().plus(MAX_LIFETIME).getEpochSecond();
        String body = VERSION + '.' + encode(canonicalSubject) + '.' + expiresAt + '.' + encode(canonicalNonce);
        return body + '.' + Base64.getUrlEncoder().withoutPadding().encodeToString(sign(body));
    }

    @Override
    public VerifiedProviderSubject verify(String assertion, String expectedNonce) {
        String[] parts = assertion == null ? new String[0] : assertion.split("\\.", 5);
        if (parts.length != 5 || !VERSION.equals(parts[0])) {
            throw new ProviderVerificationException("invalid local assertion");
        }
        String body = String.join(".", parts[0], parts[1], parts[2], parts[3]);
        byte[] signature;
        try {
            signature = Base64.getUrlDecoder().decode(parts[4]);
        } catch (IllegalArgumentException exception) {
            throw new ProviderVerificationException("invalid local assertion signature");
        }
        if (!MessageDigest.isEqual(sign(body), signature)) {
            throw new ProviderVerificationException("invalid local assertion signature");
        }
        String subject = decode(parts[1]);
        String nonce = decode(parts[3]);
        if (!MessageDigest.isEqual(
                nonce.getBytes(StandardCharsets.UTF_8),
                requireBounded(expectedNonce, 256, "nonce").getBytes(StandardCharsets.UTF_8))) {
            throw new ProviderVerificationException("invalid local assertion nonce");
        }
        Instant expiresAt;
        try {
            expiresAt = Instant.ofEpochSecond(Long.parseLong(parts[2]));
        } catch (RuntimeException exception) {
            throw new ProviderVerificationException("invalid local assertion expiry");
        }
        Instant now = clock.instant();
        if (!expiresAt.isAfter(now) || expiresAt.isAfter(now.plus(MAX_LIFETIME).plusSeconds(1))) {
            throw new ProviderVerificationException("expired local assertion");
        }
        return new VerifiedProviderSubject(ISSUER, subject, Optional.empty(), false);
    }

    private byte[] sign(String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return mac.doFinal(body.getBytes(StandardCharsets.US_ASCII));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HMAC-SHA-256 unavailable", exception);
        }
    }

    private static String encode(String value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private static String decode(String value) {
        try {
            return new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException exception) {
            throw new ProviderVerificationException("invalid local assertion encoding");
        }
    }

    private static String requireBounded(String value, int maximum, String name) {
        if (value == null || value.isBlank() || value.length() > maximum) {
            throw new ProviderVerificationException(name + " is invalid");
        }
        return value;
    }
}

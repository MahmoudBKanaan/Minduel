package com.minduel.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.identity.application.port.ProviderAssertionPort.VerifiedProviderSubject;
import com.minduel.identity.infrastructure.provider.GoogleIdentityVerifier;
import com.minduel.identity.infrastructure.provider.ProviderVerificationException;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Google ID token verification: issuer, audience, nonce, time, signature and wrong-client failures.
 */
class GoogleIdentityVerifierTest {

    private static final Instant NOW = Instant.parse("2026-07-20T10:00:00Z");
    private static final String CLIENT_ID = "minduel-android.apps.googleusercontent.com";
    private static final String NONCE = "client-nonce-xyz";

    private KeyPair keyPair;
    private GoogleIdentityVerifier verifier;

    @BeforeEach
    void setUp() throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        keyPair = gen.generateKeyPair();
        PublicKey publicKey = keyPair.getPublic();
        verifier = new GoogleIdentityVerifier(
                kid -> "test-kid".equals(kid) ? Optional.of(publicKey) : Optional.empty(),
                Set.of(CLIENT_ID),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void acceptsValidToken() throws Exception {
        String token = signedToken(validClaims());
        VerifiedProviderSubject subject = verifier.verify(token, NONCE);
        assertEquals("https://accounts.google.com", subject.issuer());
        assertEquals("google-sub-1", subject.subject());
        assertTrue(!subject.subject().contains("@"));
    }

    @Test
    void rejectsInvalidIssuer() throws Exception {
        Map<String, Object> claims = validClaims();
        claims.put("iss", "https://evil.example");
        assertThrows(ProviderVerificationException.class, () -> verifier.verify(signedToken(claims), NONCE));
    }

    @Test
    void rejectsWrongAudienceClient() throws Exception {
        Map<String, Object> claims = validClaims();
        claims.put("aud", "other-app.apps.googleusercontent.com");
        assertThrows(ProviderVerificationException.class, () -> verifier.verify(signedToken(claims), NONCE));
    }

    @Test
    void rejectsNonceMismatch() throws Exception {
        assertThrows(
                ProviderVerificationException.class,
                () -> verifier.verify(signedToken(validClaims()), "different-nonce"));
    }

    @Test
    void rejectsExpiredAndFutureTokens() throws Exception {
        Map<String, Object> expired = validClaims();
        expired.put("iat", NOW.minusSeconds(7200).getEpochSecond());
        expired.put("exp", NOW.minusSeconds(3600).getEpochSecond());
        assertThrows(ProviderVerificationException.class, () -> verifier.verify(signedToken(expired), NONCE));

        Map<String, Object> future = validClaims();
        future.put("iat", NOW.plusSeconds(3600).getEpochSecond());
        future.put("exp", NOW.plusSeconds(7200).getEpochSecond());
        assertThrows(ProviderVerificationException.class, () -> verifier.verify(signedToken(future), NONCE));
    }

    @Test
    void rejectsInvalidSignatureAndUnknownKid() throws Exception {
        String valid = signedToken(validClaims());
        String tampered = valid.substring(0, valid.length() - 4) + "dead";
        assertThrows(ProviderVerificationException.class, () -> verifier.verify(tampered, NONCE));

        String unknownKid = jwt(keyPair.getPrivate(), Map.of("alg", "RS256", "kid", "other-kid"), validClaims());
        assertThrows(ProviderVerificationException.class, () -> verifier.verify(unknownKid, NONCE));
    }

    private Map<String, Object> validClaims() {
        return new java.util.LinkedHashMap<>(Map.of(
                "iss",
                "https://accounts.google.com",
                "aud",
                CLIENT_ID,
                "sub",
                "google-sub-1",
                "nonce",
                NONCE,
                "iat",
                NOW.getEpochSecond(),
                "exp",
                NOW.plusSeconds(3600).getEpochSecond(),
                "email",
                "user@gmail.com",
                "email_verified",
                true));
    }

    private String signedToken(Map<String, Object> claims) throws Exception {
        return jwt(keyPair.getPrivate(), Map.of("alg", "RS256", "kid", "test-kid"), claims);
    }

    private static String jwt(PrivateKey privateKey, Map<String, Object> header, Map<String, Object> payload)
            throws Exception {
        String h = b64(json(header).getBytes(StandardCharsets.UTF_8));
        String p = b64(json(payload).getBytes(StandardCharsets.UTF_8));
        String signingInput = h + "." + p;
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(privateKey);
        signature.update(signingInput.getBytes(StandardCharsets.US_ASCII));
        return signingInput + "." + b64(signature.sign());
    }

    private static String json(Map<String, Object> map) {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Object> e : map.entrySet()) {
            if (!first) {
                sb.append(',');
            }
            first = false;
            sb.append('"').append(e.getKey()).append("\":");
            Object v = e.getValue();
            if (v instanceof String s) {
                sb.append('"').append(s).append('"');
            } else {
                sb.append(v);
            }
        }
        return sb.append('}').toString();
    }

    private static String b64(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}

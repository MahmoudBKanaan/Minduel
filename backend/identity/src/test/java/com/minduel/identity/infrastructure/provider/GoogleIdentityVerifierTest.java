package com.minduel.identity.infrastructure.provider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.identity.application.port.ProviderAssertionPort.VerifiedProviderSubject;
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

class GoogleIdentityVerifierTest {

    private static final Instant NOW = Instant.parse("2026-07-19T22:00:00Z");
    private static final String CLIENT_ID = "minduel-android.apps.googleusercontent.com";
    private static final String NONCE = "client-nonce-abc";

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
    void verifiesValidTokenAndBindsSubjectNotEmail() throws Exception {
        String token = jwt(
                keyPair.getPrivate(),
                Map.of("alg", "RS256", "kid", "test-kid", "typ", "JWT"),
                Map.of(
                        "iss",
                        "https://accounts.google.com",
                        "aud",
                        CLIENT_ID,
                        "sub",
                        "google-subject-1",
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

        VerifiedProviderSubject subject = verifier.verify(token, NONCE);
        assertEquals("https://accounts.google.com", subject.issuer());
        assertEquals("google-subject-1", subject.subject());
        assertTrue(subject.subject().equals("google-subject-1"));
        // Durable binding is sub, not email
        assertTrue(!subject.subject().contains("@"));
    }

    @Test
    void rejectsBadSignatureIssuerAudienceNonceAndTime() throws Exception {
        // Wrong signature (flip last chars of sig)
        String valid = jwt(
                keyPair.getPrivate(),
                Map.of("alg", "RS256", "kid", "test-kid"),
                Map.of(
                        "iss",
                        "https://accounts.google.com",
                        "aud",
                        CLIENT_ID,
                        "sub",
                        "s1",
                        "nonce",
                        NONCE,
                        "iat",
                        NOW.getEpochSecond(),
                        "exp",
                        NOW.plusSeconds(3600).getEpochSecond()));
        String tampered = valid.substring(0, valid.length() - 2) + "aa";
        assertThrows(ProviderVerificationException.class, () -> verifier.verify(tampered, NONCE));

        assertThrows(
                ProviderVerificationException.class,
                () -> verifier.verify(
                        jwt(
                                keyPair.getPrivate(),
                                Map.of("alg", "RS256", "kid", "test-kid"),
                                Map.of(
                                        "iss",
                                        "https://evil.example",
                                        "aud",
                                        CLIENT_ID,
                                        "sub",
                                        "s1",
                                        "nonce",
                                        NONCE,
                                        "iat",
                                        NOW.getEpochSecond(),
                                        "exp",
                                        NOW.plusSeconds(3600).getEpochSecond())),
                        NONCE));

        assertThrows(
                ProviderVerificationException.class,
                () -> verifier.verify(
                        jwt(
                                keyPair.getPrivate(),
                                Map.of("alg", "RS256", "kid", "test-kid"),
                                Map.of(
                                        "iss",
                                        "https://accounts.google.com",
                                        "aud",
                                        "other-client.apps.googleusercontent.com",
                                        "sub",
                                        "s1",
                                        "nonce",
                                        NONCE,
                                        "iat",
                                        NOW.getEpochSecond(),
                                        "exp",
                                        NOW.plusSeconds(3600).getEpochSecond())),
                        NONCE));

        assertThrows(
                ProviderVerificationException.class,
                () -> verifier.verify(
                        jwt(
                                keyPair.getPrivate(),
                                Map.of("alg", "RS256", "kid", "test-kid"),
                                Map.of(
                                        "iss",
                                        "https://accounts.google.com",
                                        "aud",
                                        CLIENT_ID,
                                        "sub",
                                        "s1",
                                        "nonce",
                                        "wrong-nonce",
                                        "iat",
                                        NOW.getEpochSecond(),
                                        "exp",
                                        NOW.plusSeconds(3600).getEpochSecond())),
                        NONCE));

        assertThrows(
                ProviderVerificationException.class,
                () -> verifier.verify(
                        jwt(
                                keyPair.getPrivate(),
                                Map.of("alg", "RS256", "kid", "test-kid"),
                                Map.of(
                                        "iss",
                                        "https://accounts.google.com",
                                        "aud",
                                        CLIENT_ID,
                                        "sub",
                                        "s1",
                                        "nonce",
                                        NONCE,
                                        "iat",
                                        NOW.minusSeconds(7200).getEpochSecond(),
                                        "exp",
                                        NOW.minusSeconds(3600).getEpochSecond())),
                        NONCE));
    }

    @Test
    void neverTrustsEmailAsDurableKey() throws Exception {
        String token = jwt(
                keyPair.getPrivate(),
                Map.of("alg", "RS256", "kid", "test-kid"),
                Map.of(
                        "iss",
                        "https://accounts.google.com",
                        "aud",
                        CLIENT_ID,
                        "sub",
                        "stable-sub",
                        "nonce",
                        NONCE,
                        "iat",
                        NOW.getEpochSecond(),
                        "exp",
                        NOW.plusSeconds(3600).getEpochSecond(),
                        "email",
                        "attacker@evil.com",
                        "email_verified",
                        true));
        VerifiedProviderSubject subject = verifier.verify(token, NONCE);
        assertEquals("stable-sub", subject.subject());
        assertEquals("https://accounts.google.com", subject.issuer());
    }

    private static String jwt(PrivateKey privateKey, Map<String, Object> header, Map<String, Object> payload)
            throws Exception {
        String h = b64(json(header).getBytes(StandardCharsets.UTF_8));
        String p = b64(json(payload).getBytes(StandardCharsets.UTF_8));
        String signingInput = h + "." + p;
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(privateKey);
        signature.update(signingInput.getBytes(StandardCharsets.US_ASCII));
        String s = b64(signature.sign());
        return signingInput + "." + s;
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
            } else if (v instanceof Boolean || v instanceof Number) {
                sb.append(v);
            } else {
                sb.append('"').append(v).append('"');
            }
        }
        return sb.append('}').toString();
    }

    private static String b64(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}

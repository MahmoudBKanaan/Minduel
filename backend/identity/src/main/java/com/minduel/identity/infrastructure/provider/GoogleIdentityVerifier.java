package com.minduel.identity.infrastructure.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.identity.application.port.ProviderAssertionPort.VerifiedProviderSubject;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.math.BigInteger;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Verifies Google ID tokens for Android Credential Manager sign-in: signature (via JWKS), issuer,
 * audience (approved Android client IDs), nonce, token time window and subject binding. Email is
 * never trusted as the durable identity key.
 */
public final class GoogleIdentityVerifier {
    public static final String ISSUER_HTTPS = "https://accounts.google.com";
    public static final String ISSUER_ACCOUNTS = "accounts.google.com";
    public static final Set<String> APPROVED_ISSUERS = Set.of(ISSUER_HTTPS, ISSUER_ACCOUNTS);

    private final GoogleJwksKeySource jwks;
    private final Set<String> approvedAudiences;
    private final Clock clock;
    private final ObjectMapper mapper;
    private final long clockSkewSeconds;
    private final EmailClaimProtector emailProtector;

    public GoogleIdentityVerifier(
            GoogleJwksKeySource jwks, Set<String> approvedAndroidClientIds, Clock clock) {
        this(jwks, approvedAndroidClientIds, clock, new ObjectMapper(), 60, email -> Optional.empty());
    }

    public GoogleIdentityVerifier(
            GoogleJwksKeySource jwks,
            Set<String> approvedAndroidClientIds,
            Clock clock,
            ObjectMapper mapper,
            long clockSkewSeconds,
            EmailClaimProtector emailProtector) {
        this.jwks = Objects.requireNonNull(jwks, "jwks");
        if (approvedAndroidClientIds == null || approvedAndroidClientIds.isEmpty()) {
            throw new IllegalArgumentException("at least one approved Android client id is required");
        }
        this.approvedAudiences = Set.copyOf(approvedAndroidClientIds);
        this.clock = Objects.requireNonNull(clock, "clock");
        this.mapper = Objects.requireNonNull(mapper, "mapper");
        this.clockSkewSeconds = clockSkewSeconds;
        this.emailProtector = Objects.requireNonNull(emailProtector, "emailProtector");
    }

    /**
     * Verifies a compact-serialized Google ID token and returns issuer+subject binding.
     *
     * @param idToken compact JWT
     * @param expectedNonce client nonce that must match the token {@code nonce} claim
     */
    public VerifiedProviderSubject verify(String idToken, String expectedNonce) {
        Objects.requireNonNull(idToken, "idToken");
        Objects.requireNonNull(expectedNonce, "expectedNonce");
        if (expectedNonce.isBlank()) {
            throw new ProviderVerificationException("nonce is required");
        }

        String[] parts = idToken.split("\\.");
        if (parts.length != 3) {
            throw new ProviderVerificationException("id token must be a compact JWT");
        }

        JsonNode header = parseJson(b64Url(parts[0]), "header");
        JsonNode payload = parseJson(b64Url(parts[1]), "payload");

        String alg = text(header, "alg");
        if (!"RS256".equals(alg)) {
            throw new ProviderVerificationException("unsupported alg: " + alg);
        }
        String kid = text(header, "kid");
        if (kid == null || kid.isBlank()) {
            throw new ProviderVerificationException("kid is required");
        }

        PublicKey publicKey = jwks.resolve(kid)
                .orElseThrow(() -> new ProviderVerificationException("unknown signing key: " + kid));
        verifySignature(parts[0] + "." + parts[1], parts[2], publicKey);

        String iss = text(payload, "iss");
        if (iss == null || !APPROVED_ISSUERS.contains(iss)) {
            throw new ProviderVerificationException("invalid issuer");
        }

        String aud = text(payload, "aud");
        if (aud == null || !approvedAudiences.contains(aud)) {
            // Also accept aud as JSON array with one approved client id
            if (payload.has("aud") && payload.get("aud").isArray()) {
                boolean ok = false;
                for (JsonNode node : payload.get("aud")) {
                    if (approvedAudiences.contains(node.asText())) {
                        ok = true;
                        break;
                    }
                }
                if (!ok) {
                    throw new ProviderVerificationException("audience is not an approved Android client");
                }
            } else {
                throw new ProviderVerificationException("audience is not an approved Android client");
            }
        }

        String nonce = text(payload, "nonce");
        if (nonce == null || !constantTimeEquals(nonce, expectedNonce)) {
            throw new ProviderVerificationException("nonce mismatch");
        }

        Instant now = clock.instant();
        long exp = longClaim(payload, "exp");
        long iat = longClaim(payload, "iat");
        if (exp <= 0 || iat <= 0) {
            throw new ProviderVerificationException("exp and iat are required");
        }
        Instant expiresAt = Instant.ofEpochSecond(exp);
        Instant issuedAt = Instant.ofEpochSecond(iat);
        if (now.isAfter(expiresAt.plusSeconds(clockSkewSeconds))) {
            throw new ProviderVerificationException("token expired");
        }
        if (issuedAt.isAfter(now.plusSeconds(clockSkewSeconds))) {
            throw new ProviderVerificationException("token issued in the future");
        }
        if (payload.has("nbf")) {
            Instant nbf = Instant.ofEpochSecond(longClaim(payload, "nbf"));
            if (now.isBefore(nbf.minusSeconds(clockSkewSeconds))) {
                throw new ProviderVerificationException("token not yet valid");
            }
        }

        String sub = text(payload, "sub");
        if (sub == null || sub.isBlank()) {
            throw new ProviderVerificationException("subject is required");
        }
        // Never use email as durable identity; only optionally attach encrypted claim.
        Optional<byte[]> emailCipher = Optional.empty();
        boolean emailVerified = false;
        if (payload.has("email") && payload.get("email").isTextual()) {
            String email = payload.get("email").asText();
            emailVerified = payload.path("email_verified").asBoolean(false);
            // Email is never returned as issuer/subject; encrypt if policy allows storage.
            emailCipher = emailProtector.protect(email);
            // Explicitly ignore email for binding even when present.
        }

        return new VerifiedProviderSubject(iss, sub, emailCipher, emailVerified);
    }

    private void verifySignature(String signingInput, String signatureB64, PublicKey publicKey) {
        try {
            byte[] signature = Base64.getUrlDecoder().decode(pad(signatureB64));
            Signature verifier = Signature.getInstance("SHA256withRSA");
            verifier.initVerify(publicKey);
            verifier.update(signingInput.getBytes(StandardCharsets.US_ASCII));
            if (!verifier.verify(signature)) {
                throw new ProviderVerificationException("invalid signature");
            }
        } catch (ProviderVerificationException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ProviderVerificationException("signature verification failed", ex);
        }
    }

    private JsonNode parseJson(byte[] bytes, String label) {
        try {
            return mapper.readTree(bytes);
        } catch (Exception ex) {
            throw new ProviderVerificationException("invalid JWT " + label, ex);
        }
    }

    private static byte[] b64Url(String value) {
        return Base64.getUrlDecoder().decode(pad(value));
    }

    private static String pad(String b64) {
        int mod = b64.length() % 4;
        if (mod == 0) {
            return b64;
        }
        return b64 + "====".substring(mod);
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private static long longClaim(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.canConvertToLong()) {
            return -1;
        }
        return value.asLong();
    }

    private static boolean constantTimeEquals(String a, String b) {
        byte[] x = a.getBytes(StandardCharsets.UTF_8);
        byte[] y = b.getBytes(StandardCharsets.UTF_8);
        if (x.length != y.length) {
            return false;
        }
        int r = 0;
        for (int i = 0; i < x.length; i++) {
            r |= x[i] ^ y[i];
        }
        return r == 0;
    }

    /** Resolves Google JWKS public keys by {@code kid}. */
    @FunctionalInterface
    public interface GoogleJwksKeySource {
        Optional<PublicKey> resolve(String kid);
    }

    /**
     * Optional email claim encryption. Implementations must never treat email as the account key.
     */
    @FunctionalInterface
    public interface EmailClaimProtector {
        Optional<byte[]> protect(String email);
    }

    /** Builds an RSA public key from JWKS {@code n}/{@code e} modulus/exponent (base64url). */
    public static RSAPublicKey rsaPublicKeyFromJwks(String nB64Url, String eB64Url) {
        try {
            byte[] n = Base64.getUrlDecoder().decode(pad(nB64Url));
            byte[] e = Base64.getUrlDecoder().decode(pad(eB64Url));
            RSAPublicKeySpec spec = new RSAPublicKeySpec(new BigInteger(1, n), new BigInteger(1, e));
            return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(spec);
        } catch (Exception ex) {
            throw new ProviderVerificationException("invalid JWKS RSA parameters", ex);
        }
    }

    public static String normalizeClientId(String clientId) {
        return Objects.requireNonNull(clientId, "clientId").trim().toLowerCase(Locale.ROOT);
    }
}

package com.minduel.identity.infrastructure.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.identity.application.port.ProviderAssertionPort.VerifiedProviderSubject;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.time.Clock;
import java.util.Arrays;
import java.util.Base64;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Verifies WebAuthn / passkey authentication assertions: challenge binding, origin and RP ID,
 * signature over authenticator data + clientDataHash, and signature counter monotonicity against
 * the registered public credential.
 */
public final class PasskeyVerifier {
    public static final String ISSUER = "webauthn:passkey";

    private final RegisteredCredentialStore credentials;
    private final Set<String> approvedOrigins;
    private final String rpId;
    private final ObjectMapper mapper;
    private final Clock clock;

    public PasskeyVerifier(RegisteredCredentialStore credentials, Set<String> approvedOrigins, String rpId) {
        this(credentials, approvedOrigins, rpId, new ObjectMapper(), Clock.systemUTC());
    }

    public PasskeyVerifier(
            RegisteredCredentialStore credentials,
            Set<String> approvedOrigins,
            String rpId,
            ObjectMapper mapper,
            Clock clock) {
        this.credentials = Objects.requireNonNull(credentials, "credentials");
        if (approvedOrigins == null || approvedOrigins.isEmpty()) {
            throw new IllegalArgumentException("approvedOrigins required");
        }
        this.approvedOrigins = Set.copyOf(approvedOrigins);
        this.rpId = Objects.requireNonNull(rpId, "rpId").trim().toLowerCase(Locale.ROOT);
        if (this.rpId.isEmpty()) {
            throw new IllegalArgumentException("rpId required");
        }
        this.mapper = Objects.requireNonNull(mapper, "mapper");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Verifies a JSON WebAuthn assertion payload.
     *
     * <p>Expected JSON shape (fields base64url-encoded where noted):
     *
     * <pre>
     * {
     *   "credentialId": "...",
     *   "clientDataJSON": "&lt;b64url&gt;",
     *   "authenticatorData": "&lt;b64url&gt;",
     *   "signature": "&lt;b64url&gt;",
     *   "userHandle": "optional-subject"
     * }
     * </pre>
     */
    public VerifiedProviderSubject verify(String assertionJson, String expectedChallenge) {
        Objects.requireNonNull(assertionJson, "assertionJson");
        Objects.requireNonNull(expectedChallenge, "expectedChallenge");
        if (expectedChallenge.isBlank()) {
            throw new ProviderVerificationException("challenge is required");
        }

        final JsonNode root;
        try {
            root = mapper.readTree(assertionJson);
        } catch (Exception ex) {
            throw new ProviderVerificationException("invalid passkey assertion JSON", ex);
        }

        String credentialId = text(root, "credentialId");
        if (credentialId == null || credentialId.isBlank()) {
            throw new ProviderVerificationException("credentialId is required");
        }

        RegisteredCredential registered = credentials
                .findByCredentialId(credentialId)
                .orElseThrow(() -> new ProviderVerificationException("unknown credential"));

        byte[] clientDataJson = b64Url(text(root, "clientDataJSON"));
        byte[] authenticatorData = b64Url(text(root, "authenticatorData"));
        byte[] signatureBytes = b64Url(text(root, "signature"));

        JsonNode clientData = parseJson(clientDataJson, "clientDataJSON");
        String type = text(clientData, "type");
        if (!"webauthn.get".equals(type)) {
            throw new ProviderVerificationException("clientData type must be webauthn.get");
        }
        String challenge = text(clientData, "challenge");
        if (challenge == null || !constantTimeEquals(challenge, expectedChallenge)) {
            throw new ProviderVerificationException("challenge mismatch");
        }
        String origin = text(clientData, "origin");
        if (origin == null || !approvedOrigins.contains(origin)) {
            throw new ProviderVerificationException("origin is not approved");
        }

        // RP ID hash: first 32 bytes of authenticatorData must equal SHA-256(rpId)
        if (authenticatorData.length < 37) {
            throw new ProviderVerificationException("authenticatorData too short");
        }
        byte[] rpIdHash = Arrays.copyOfRange(authenticatorData, 0, 32);
        byte[] expectedRpIdHash = sha256(rpId.getBytes(StandardCharsets.UTF_8));
        if (!MessageDigest.isEqual(rpIdHash, expectedRpIdHash)) {
            throw new ProviderVerificationException("rpId hash mismatch");
        }

        // Flags byte at offset 32; user-present bit (0x01) required.
        int flags = authenticatorData[32] & 0xFF;
        if ((flags & 0x01) == 0) {
            throw new ProviderVerificationException("user presence required");
        }

        // Signature counter at bytes 33..36 (big-endian uint32)
        long signCount = unsignedInt(authenticatorData, 33);
        long previous = registered.signatureCounter();
        if (signCount != 0 || previous != 0) {
            // Policy: counter must strictly increase when either side is non-zero (cloned authenticator detection).
            if (signCount <= previous) {
                throw new ProviderVerificationException("signature counter did not increase");
            }
        }

        byte[] clientDataHash = sha256(clientDataJson);
        byte[] signedPayload = concat(authenticatorData, clientDataHash);
        if (!verifySignature(registered.publicKeySpki(), registered.algorithm(), signedPayload, signatureBytes)) {
            throw new ProviderVerificationException("invalid passkey signature");
        }

        credentials.updateSignatureCounter(credentialId, signCount);

        String subject = Optional.ofNullable(text(root, "userHandle"))
                .filter(s -> !s.isBlank())
                .orElse(registered.userHandle());
        if (subject == null || subject.isBlank()) {
            subject = credentialId;
        }

        // Email is never derived from passkeys.
        return new VerifiedProviderSubject(ISSUER, subject, Optional.empty(), false);
    }

    private static boolean verifySignature(byte[] publicKeySpki, String algorithm, byte[] data, byte[] signature) {
        try {
            PublicKey key = KeyFactory.getInstance(algorithm.startsWith("ES") ? "EC" : "RSA")
                    .generatePublic(new X509EncodedKeySpec(publicKeySpki));
            String jca =
                    switch (algorithm) {
                        case "ES256" -> "SHA256withECDSA";
                        case "RS256" -> "SHA256withRSA";
                        default -> throw new ProviderVerificationException("unsupported algorithm: " + algorithm);
                    };
            Signature verifier = Signature.getInstance(jca);
            verifier.initVerify(key);
            verifier.update(data);
            return verifier.verify(signature);
        } catch (ProviderVerificationException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ProviderVerificationException("passkey signature verification failed", ex);
        }
    }

    private JsonNode parseJson(byte[] bytes, String label) {
        try {
            return mapper.readTree(bytes);
        } catch (Exception ex) {
            throw new ProviderVerificationException("invalid " + label, ex);
        }
    }

    private static String text(JsonNode node, String field) {
        if (node == null) {
            return null;
        }
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private static byte[] b64Url(String value) {
        if (value == null || value.isBlank()) {
            throw new ProviderVerificationException("missing base64url field");
        }
        try {
            return Base64.getUrlDecoder().decode(pad(value));
        } catch (IllegalArgumentException ex) {
            throw new ProviderVerificationException("invalid base64url", ex);
        }
    }

    private static String pad(String b64) {
        int mod = b64.length() % 4;
        if (mod == 0) {
            return b64;
        }
        return b64 + "====".substring(mod);
    }

    private static byte[] sha256(byte[] input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(input);
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private static long unsignedInt(byte[] data, int offset) {
        return ((data[offset] & 0xFFL) << 24)
                | ((data[offset + 1] & 0xFFL) << 16)
                | ((data[offset + 2] & 0xFFL) << 8)
                | (data[offset + 3] & 0xFFL);
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] out = new byte[a.length + b.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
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

    public record RegisteredCredential(
            String credentialId, String userHandle, byte[] publicKeySpki, String algorithm, long signatureCounter) {
        public RegisteredCredential {
            Objects.requireNonNull(credentialId, "credentialId");
            Objects.requireNonNull(userHandle, "userHandle");
            Objects.requireNonNull(publicKeySpki, "publicKeySpki");
            Objects.requireNonNull(algorithm, "algorithm");
            publicKeySpki = publicKeySpki.clone();
            if (signatureCounter < 0) {
                throw new IllegalArgumentException("signatureCounter must be non-negative");
            }
        }

        @Override
        public byte[] publicKeySpki() {
            return publicKeySpki.clone();
        }
    }

    public interface RegisteredCredentialStore {
        Optional<RegisteredCredential> findByCredentialId(String credentialId);

        void updateSignatureCounter(String credentialId, long newCounter);
    }
}

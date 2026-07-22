package com.minduel.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.identity.application.port.ProviderAssertionPort.VerifiedProviderSubject;
import com.minduel.identity.infrastructure.provider.PasskeyVerifier;
import com.minduel.identity.infrastructure.provider.PasskeyVerifier.RegisteredCredential;
import com.minduel.identity.infrastructure.provider.PasskeyVerifier.RegisteredCredentialStore;
import com.minduel.identity.infrastructure.provider.ProviderVerificationException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Passkey/WebAuthn verification: challenge replay, origin mismatch and invalid signature. */
class PasskeyVerifierTest {

    private static final String RP_ID = "minduel.app";
    private static final String ORIGIN = "https://minduel.app";
    private static final String CHALLENGE = "challenge-one-time";
    private static final String CRED_ID = "cred-passkey-1";

    private KeyPair keyPair;
    private InMemoryStore store;
    private PasskeyVerifier verifier;

    @BeforeEach
    void setUp() throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("EC");
        gen.initialize(new ECGenParameterSpec("secp256r1"));
        keyPair = gen.generateKeyPair();
        store = new InMemoryStore();
        store.put(new RegisteredCredential(
                CRED_ID, "user-1", keyPair.getPublic().getEncoded(), "ES256", 1L));
        verifier = new PasskeyVerifier(store, Set.of(ORIGIN), RP_ID);
    }

    @Test
    void acceptsValidAssertion() throws Exception {
        VerifiedProviderSubject subject =
                verifier.verify(buildAssertion(CRED_ID, CHALLENGE, ORIGIN, 2L, keyPair), CHALLENGE);
        assertEquals(PasskeyVerifier.ISSUER, subject.issuer());
        assertEquals("user-1", subject.subject());
        assertTrue(subject.emailCiphertext().isEmpty());
    }

    @Test
    void rejectsChallengeReplayMismatch() throws Exception {
        String assertion = buildAssertion(CRED_ID, CHALLENGE, ORIGIN, 2L, keyPair);
        assertThrows(
                ProviderVerificationException.class,
                () -> verifier.verify(assertion, "replayed-or-different-challenge"));
    }

    @Test
    void rejectsOriginMismatch() throws Exception {
        assertThrows(
                ProviderVerificationException.class,
                () -> verifier.verify(
                        buildAssertion(CRED_ID, CHALLENGE, "https://evil.example", 2L, keyPair),
                        CHALLENGE));
    }

    @Test
    void rejectsInvalidSignature() throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("EC");
        gen.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair other = gen.generateKeyPair();
        assertThrows(
                ProviderVerificationException.class,
                () -> verifier.verify(buildAssertion(CRED_ID, CHALLENGE, ORIGIN, 3L, other), CHALLENGE));
    }

    private static String buildAssertion(
            String credentialId, String challenge, String origin, long signCount, KeyPair keys)
            throws Exception {
        String clientData = "{\"type\":\"webauthn.get\",\"challenge\":\""
                + challenge
                + "\",\"origin\":\""
                + origin
                + "\"}";
        byte[] clientDataBytes = clientData.getBytes(StandardCharsets.UTF_8);
        byte[] rpIdHash = MessageDigest.getInstance("SHA-256").digest(RP_ID.getBytes(StandardCharsets.UTF_8));
        ByteBuffer authData = ByteBuffer.allocate(37);
        authData.put(rpIdHash);
        authData.put((byte) 0x01);
        authData.putInt((int) signCount);
        byte[] authenticatorData = authData.array();
        byte[] clientDataHash = MessageDigest.getInstance("SHA-256").digest(clientDataBytes);
        byte[] signed = new byte[authenticatorData.length + clientDataHash.length];
        System.arraycopy(authenticatorData, 0, signed, 0, authenticatorData.length);
        System.arraycopy(clientDataHash, 0, signed, authenticatorData.length, clientDataHash.length);
        Signature signature = Signature.getInstance("SHA256withECDSA");
        signature.initSign(keys.getPrivate());
        signature.update(signed);
        byte[] sig = signature.sign();
        return "{"
                + "\"credentialId\":\""
                + credentialId
                + "\","
                + "\"clientDataJSON\":\""
                + b64(clientDataBytes)
                + "\","
                + "\"authenticatorData\":\""
                + b64(authenticatorData)
                + "\","
                + "\"signature\":\""
                + b64(sig)
                + "\","
                + "\"userHandle\":\"user-1\""
                + "}";
    }

    private static String b64(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static final class InMemoryStore implements RegisteredCredentialStore {
        final Map<String, RegisteredCredential> byId = new ConcurrentHashMap<>();
        final Map<String, AtomicLong> counters = new ConcurrentHashMap<>();

        void put(RegisteredCredential credential) {
            byId.put(credential.credentialId(), credential);
            counters.put(credential.credentialId(), new AtomicLong(credential.signatureCounter()));
        }

        @Override
        public Optional<RegisteredCredential> findByCredentialId(String credentialId) {
            RegisteredCredential base = byId.get(credentialId);
            if (base == null) {
                return Optional.empty();
            }
            return Optional.of(new RegisteredCredential(
                    base.credentialId(),
                    base.userHandle(),
                    base.publicKeySpki(),
                    base.algorithm(),
                    counters.get(credentialId).get()));
        }

        @Override
        public void updateSignatureCounter(String credentialId, long newCounter) {
            counters.get(credentialId).set(newCounter);
        }
    }
}

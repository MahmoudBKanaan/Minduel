package com.minduel.battle.application.media;

import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.KeyGenerator;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Service;

/**
 * Per-battle ephemeral media E2EE keys (KB D-035 / §24.4).
 *
 * <p>The participant supplies a P-256 SubjectPublicKeyInfo value generated in the Android process.
 * The server creates a fresh P-256 key pair for every envelope, performs ECDH, derives an AES-256
 * wrapping key with HKDF-SHA-256, and wraps the battle media key with AES-GCM. The battle/account
 * binding and client-key fingerprint are authenticated as AAD. This is real public-key key
 * agreement; a public string is never hashed and used as an encryption key.
 *
 * <p>Battle keys are held only in this process, are never logged or persisted, and are zeroed when
 * the battle terminates.
 */
@Service
public final class E2eeKeyEnvelopeService {
    public static final String CLIENT_KEY_PREFIX = "p256.";
    public static final String ENVELOPE_VERSION = "v2";

    private static final String CURVE = "secp256r1";
    private static final String ECDH = "ECDH";
    private static final String AES = "AES";
    private static final String AES_GCM = "AES/GCM/NoPadding";
    private static final String HMAC_SHA_256 = "HmacSHA256";
    private static final byte[] HKDF_INFO_PREFIX = "minduel-livekit-e2ee-wrap-v2".getBytes(StandardCharsets.UTF_8);
    private static final int MEDIA_KEY_BITS = 256;
    private static final int HKDF_SALT_BYTES = 32;
    private static final int GCM_IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;
    private static final int MAX_CLIENT_KEY_CHARS = 512;
    private static final ECParameterSpec P_256_PARAMETERS = p256Parameters();

    private final SecureRandom secureRandom;
    private final Map<UUID, byte[]> mediaKeysByBattle = new ConcurrentHashMap<>();

    @org.springframework.beans.factory.annotation.Autowired
    public E2eeKeyEnvelopeService() {
        this(new SecureRandom());
    }

    E2eeKeyEnvelopeService(SecureRandom secureRandom) {
        this.secureRandom = Objects.requireNonNull(secureRandom, "secureRandom");
    }

    /** Returns a participant-specific envelope while retaining the plaintext battle key in memory. */
    public synchronized String wrapForParticipant(UUID battleId, UUID accountId, String participantPublicKey) {
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(accountId, "accountId");
        PublicKey clientKey = decodeClientPublicKey(participantPublicKey);
        byte[] mediaKey = mediaKeysByBattle.computeIfAbsent(battleId, ignored -> generateMediaKey());

        byte[] sharedSecret = null;
        byte[] wrappingKey = null;
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
            generator.initialize(new ECGenParameterSpec(CURVE), secureRandom);
            KeyPair serverEphemeral = generator.generateKeyPair();

            KeyAgreement agreement = KeyAgreement.getInstance(ECDH);
            agreement.init(serverEphemeral.getPrivate());
            agreement.doPhase(clientKey, true);
            sharedSecret = agreement.generateSecret();

            byte[] salt = new byte[HKDF_SALT_BYTES];
            byte[] iv = new byte[GCM_IV_BYTES];
            secureRandom.nextBytes(salt);
            secureRandom.nextBytes(iv);
            byte[] aad = aad(battleId, accountId, clientKey.getEncoded());
            wrappingKey = hkdfSha256(sharedSecret, salt, info(battleId, accountId), 32);

            Cipher cipher = Cipher.getInstance(AES_GCM);
            cipher.init(
                    Cipher.ENCRYPT_MODE, new SecretKeySpec(wrappingKey, AES), new GCMParameterSpec(GCM_TAG_BITS, iv));
            cipher.updateAAD(aad);
            byte[] ciphertext = cipher.doFinal(mediaKey);

            Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
            return String.join(
                    ".",
                    ENVELOPE_VERSION,
                    encoder.encodeToString(serverEphemeral.getPublic().getEncoded()),
                    encoder.encodeToString(salt),
                    encoder.encodeToString(iv),
                    encoder.encodeToString(ciphertext));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("failed to create E2EE key envelope", exception);
        } finally {
            zero(sharedSecret);
            zero(wrappingKey);
        }
    }

    /** Destroys a battle key. Safe and idempotent. */
    public synchronized void destroyBattleKey(UUID battleId) {
        Objects.requireNonNull(battleId, "battleId");
        zero(mediaKeysByBattle.remove(battleId));
    }

    public boolean hasInMemoryKey(UUID battleId) {
        return mediaKeysByBattle.containsKey(battleId);
    }

    public int activeBattleKeyCount() {
        return mediaKeysByBattle.size();
    }

    public boolean persistsPlaintextToDisk() {
        return false;
    }

    private PublicKey decodeClientPublicKey(String encoded) {
        if (encoded == null || !encoded.startsWith(CLIENT_KEY_PREFIX) || encoded.length() > MAX_CLIENT_KEY_CHARS) {
            throw new IllegalArgumentException("P-256 client public key required");
        }
        try {
            byte[] der = Base64.getUrlDecoder().decode(encoded.substring(CLIENT_KEY_PREFIX.length()));
            PublicKey key = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(der));
            if (!(key instanceof ECPublicKey ecKey) || !sameCurve(ecKey.getParams(), P_256_PARAMETERS)) {
                throw new IllegalArgumentException("P-256 client public key required");
            }
            return key;
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            throw new IllegalArgumentException("invalid P-256 client public key", exception);
        }
    }

    private static ECParameterSpec p256Parameters() {
        try {
            AlgorithmParameters parameters = AlgorithmParameters.getInstance("EC");
            parameters.init(new ECGenParameterSpec(CURVE));
            return parameters.getParameterSpec(ECParameterSpec.class);
        } catch (GeneralSecurityException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    private static boolean sameCurve(ECParameterSpec candidate, ECParameterSpec expected) {
        return candidate != null
                && candidate.getCurve().equals(expected.getCurve())
                && candidate.getGenerator().equals(expected.getGenerator())
                && candidate.getOrder().equals(expected.getOrder())
                && candidate.getCofactor() == expected.getCofactor();
    }

    private byte[] generateMediaKey() {
        try {
            KeyGenerator generator = KeyGenerator.getInstance(AES);
            generator.init(MEDIA_KEY_BITS, secureRandom);
            SecretKey key = generator.generateKey();
            return key.getEncoded();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("AES-256 key generation failed", exception);
        }
    }

    private static byte[] aad(UUID battleId, UUID accountId, byte[] clientPublicKey) throws GeneralSecurityException {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] fingerprint = digest.digest(clientPublicKey);
        return (ENVELOPE_VERSION + ":" + battleId + ":" + accountId + ":"
                        + Base64.getUrlEncoder().withoutPadding().encodeToString(fingerprint))
                .getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] info(UUID battleId, UUID accountId) {
        byte[] binding = (":" + battleId + ":" + accountId).getBytes(StandardCharsets.UTF_8);
        byte[] result = Arrays.copyOf(HKDF_INFO_PREFIX, HKDF_INFO_PREFIX.length + binding.length);
        System.arraycopy(binding, 0, result, HKDF_INFO_PREFIX.length, binding.length);
        return result;
    }

    static byte[] hkdfSha256(byte[] inputKeyMaterial, byte[] salt, byte[] info, int length)
            throws GeneralSecurityException {
        Mac mac = Mac.getInstance(HMAC_SHA_256);
        mac.init(new SecretKeySpec(salt, HMAC_SHA_256));
        byte[] pseudoRandomKey = mac.doFinal(inputKeyMaterial);
        byte[] output = new byte[length];
        byte[] previous = new byte[0];
        int offset = 0;
        int counter = 1;
        try {
            while (offset < length) {
                mac.init(new SecretKeySpec(pseudoRandomKey, HMAC_SHA_256));
                mac.update(previous);
                mac.update(info);
                mac.update((byte) counter++);
                byte[] block = mac.doFinal();
                int copied = Math.min(block.length, length - offset);
                System.arraycopy(block, 0, output, offset, copied);
                offset += copied;
                zero(previous);
                previous = block;
            }
            return output;
        } finally {
            zero(previous);
            zero(pseudoRandomKey);
        }
    }

    private static void zero(byte[] bytes) {
        if (bytes != null) {
            Arrays.fill(bytes, (byte) 0);
        }
    }
}

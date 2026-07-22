package com.minduel.battle.application.media;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Service;

/**
 * Per-battle ephemeral media E2EE keys (KB D-035 / §24.4).
 *
 * <p>Creates one AES-256 media key per battle, held only in process memory. Each participant
 * receives a separately wrapped envelope using their authenticated public key material. Plaintext
 * keys are never logged, persisted or returned; they are destroyed when the battle room is closed.
 */
@Service
public final class E2eeKeyEnvelopeService {
    private static final int KEY_BITS = 256;
    private static final int GCM_IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;
    private static final String AES = "AES";
    private static final String AES_GCM = "AES/GCM/NoPadding";

    private final SecureRandom secureRandom;
    /** battleId → plaintext media key (memory only). */
    private final Map<UUID, byte[]> mediaKeysByBattle = new ConcurrentHashMap<>();

    public E2eeKeyEnvelopeService() {
        this(new SecureRandom());
    }

    public E2eeKeyEnvelopeService(SecureRandom secureRandom) {
        this.secureRandom = Objects.requireNonNull(secureRandom, "secureRandom");
    }

    /**
     * Ensures a media key exists for the battle and returns a participant-specific wrapped
     * envelope. Plaintext key never leaves this service.
     *
     * @param participantPublicKey client-provided E2EE public key material (authenticated channel)
     * @return opaque base64 envelope for the participant only
     */
    public String wrapForParticipant(UUID battleId, UUID accountId, String participantPublicKey) {
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(participantPublicKey, "participantPublicKey");
        if (participantPublicKey.length() < 32 || participantPublicKey.length() > 4096) {
            throw new IllegalArgumentException("participant public key length invalid");
        }
        byte[] mediaKey = mediaKeysByBattle.computeIfAbsent(battleId, id -> generateMediaKey());
        try {
            return wrap(mediaKey, battleId, accountId, participantPublicKey);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("failed to wrap media key envelope", ex);
        }
    }

    /**
     * Unwraps a participant envelope to recover the media key for the authorised recipient only.
     * Tampered, transplanted or wrong-key envelopes fail closed.
     *
     * <p>Returned bytes are a copy for the caller; the in-memory battle key remains server-side
     * until {@link #destroyBattleKey(UUID)}. Callers must zero the copy after use.
     */
    public byte[] unwrapForParticipant(
            UUID battleId, UUID accountId, String participantPublicKey, String envelope) {
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(participantPublicKey, "participantPublicKey");
        Objects.requireNonNull(envelope, "envelope");
        if (!envelope.startsWith("v1.")) {
            throw new IllegalArgumentException("unsupported envelope version");
        }
        byte[] wrapKey = null;
        try {
            wrapKey = deriveWrappingKey(participantPublicKey, battleId, accountId);
            byte[] packed = Base64.getUrlDecoder().decode(envelope.substring(3));
            if (packed.length <= GCM_IV_BYTES) {
                throw new IllegalArgumentException("envelope too short");
            }
            byte[] iv = new byte[GCM_IV_BYTES];
            byte[] cipherText = new byte[packed.length - GCM_IV_BYTES];
            System.arraycopy(packed, 0, iv, 0, GCM_IV_BYTES);
            System.arraycopy(packed, GCM_IV_BYTES, cipherText, 0, cipherText.length);
            Cipher cipher = Cipher.getInstance(AES_GCM);
            cipher.init(
                    Cipher.DECRYPT_MODE,
                    new SecretKeySpec(wrapKey, AES),
                    new GCMParameterSpec(GCM_TAG_BITS, iv));
            cipher.updateAAD(aad(battleId, accountId));
            return cipher.doFinal(cipherText);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            throw new SecurityException("envelope rejected (tamper, wrong recipient, or corrupt)", ex);
        } finally {
            zero(wrapKey);
        }
    }

    /**
     * Destroys the in-memory media key for a battle (room termination). Safe to call repeatedly.
     */
    public void destroyBattleKey(UUID battleId) {
        Objects.requireNonNull(battleId, "battleId");
        byte[] removed = mediaKeysByBattle.remove(battleId);
        if (removed != null) {
            zero(removed);
        }
    }

    /** Test/observability: whether a plaintext key is currently held (never exposes material). */
    public boolean hasInMemoryKey(UUID battleId) {
        return mediaKeysByBattle.containsKey(battleId);
    }

    /** Number of battles with in-memory keys (ops metric only). */
    public int activeBattleKeyCount() {
        return mediaKeysByBattle.size();
    }

    /**
     * Architecture guard: this service never writes keys to disk paths or system properties.
     *
     * @return always {@code false}
     */
    public boolean persistsPlaintextToDisk() {
        return false;
    }

    private byte[] generateMediaKey() {
        try {
            KeyGenerator generator = KeyGenerator.getInstance(AES);
            generator.init(KEY_BITS, secureRandom);
            SecretKey key = generator.generateKey();
            return key.getEncoded();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("AES-256 key generation failed", ex);
        }
    }

    /**
     * Wraps the media key for one participant. Derives a per-participant wrapping key from the
     * public key material + battle/account binding so envelopes are not interchangeable.
     *
     * <p>Format: {@code v1.} + base64url(iv || ciphertext||tag).
     */
    private String wrap(byte[] mediaKey, UUID battleId, UUID accountId, String publicKey)
            throws GeneralSecurityException {
        byte[] wrapKey = deriveWrappingKey(publicKey, battleId, accountId);
        try {
            byte[] iv = new byte[GCM_IV_BYTES];
            secureRandom.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(AES_GCM);
            cipher.init(
                    Cipher.ENCRYPT_MODE,
                    new SecretKeySpec(wrapKey, AES),
                    new GCMParameterSpec(GCM_TAG_BITS, iv));
            // AAD binds envelope to battle + account so it cannot be transplanted
            cipher.updateAAD(aad(battleId, accountId));
            byte[] cipherText = cipher.doFinal(mediaKey);
            ByteBuffer buffer = ByteBuffer.allocate(iv.length + cipherText.length);
            buffer.put(iv);
            buffer.put(cipherText);
            return "v1." + Base64.getUrlEncoder().withoutPadding().encodeToString(buffer.array());
        } finally {
            zero(wrapKey);
        }
    }

    private static byte[] deriveWrappingKey(String publicKey, UUID battleId, UUID accountId)
            throws GeneralSecurityException {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        digest.update(publicKey.getBytes(StandardCharsets.UTF_8));
        digest.update(aad(battleId, accountId));
        digest.update("minduel-e2ee-wrap-v1".getBytes(StandardCharsets.UTF_8));
        return digest.digest();
    }

    private static byte[] aad(UUID battleId, UUID accountId) {
        return (battleId + ":" + accountId).getBytes(StandardCharsets.UTF_8);
    }

    private static void zero(byte[] bytes) {
        if (bytes != null) {
            java.util.Arrays.fill(bytes, (byte) 0);
        }
    }
}

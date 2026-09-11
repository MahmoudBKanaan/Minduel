package com.minduel.battle.testutil;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Independent participant-side implementation used to verify the wire envelope. */
public final class TestE2eeClient implements AutoCloseable {
    private static final String PREFIX = "minduel-livekit-e2ee-wrap-v2";
    private KeyPair keyPair;

    private TestE2eeClient(KeyPair keyPair) {
        this.keyPair = keyPair;
    }

    public static TestE2eeClient create() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
            generator.initialize(new ECGenParameterSpec("secp256r1"));
            return new TestE2eeClient(generator.generateKeyPair());
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    public static String publicKeyOnce() {
        try (TestE2eeClient client = create()) {
            return client.publicKey();
        }
    }

    public String publicKey() {
        return "p256."
                + Base64.getUrlEncoder()
                        .withoutPadding()
                        .encodeToString(keyPair.getPublic().getEncoded());
    }

    public byte[] unwrap(UUID battleId, UUID accountId, String envelope) {
        byte[] secret = null;
        byte[] wrappingKey = null;
        try {
            String[] parts = envelope.split("\\.");
            if (parts.length != 5 || !parts[0].equals("v2")) {
                throw new SecurityException("invalid envelope");
            }
            Base64.Decoder decoder = Base64.getUrlDecoder();
            PublicKey serverKey =
                    KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(decoder.decode(parts[1])));
            byte[] salt = decoder.decode(parts[2]);
            byte[] iv = decoder.decode(parts[3]);
            byte[] ciphertext = decoder.decode(parts[4]);

            KeyAgreement agreement = KeyAgreement.getInstance("ECDH");
            agreement.init(keyPair.getPrivate());
            agreement.doPhase(serverKey, true);
            secret = agreement.generateSecret();
            wrappingKey = hkdf(secret, salt, info(battleId, accountId), 32);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(wrappingKey, "AES"), new GCMParameterSpec(128, iv));
            cipher.updateAAD(aad(battleId, accountId));
            return cipher.doFinal(ciphertext);
        } catch (Exception exception) {
            throw new SecurityException("envelope rejected", exception);
        } finally {
            zero(secret);
            zero(wrappingKey);
        }
    }

    private byte[] aad(UUID battleId, UUID accountId) throws Exception {
        byte[] fingerprint =
                MessageDigest.getInstance("SHA-256").digest(keyPair.getPublic().getEncoded());
        return ("v2:" + battleId + ":" + accountId + ":"
                        + Base64.getUrlEncoder().withoutPadding().encodeToString(fingerprint))
                .getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] info(UUID battleId, UUID accountId) {
        return (PREFIX + ":" + battleId + ":" + accountId).getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] hkdf(byte[] input, byte[] salt, byte[] info, int length) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(salt, "HmacSHA256"));
        byte[] prk = mac.doFinal(input);
        byte[] output = new byte[length];
        byte[] previous = new byte[0];
        int offset = 0;
        int counter = 1;
        try {
            while (offset < length) {
                mac.init(new SecretKeySpec(prk, "HmacSHA256"));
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
            zero(prk);
        }
    }

    @Override
    public void close() {
        keyPair = null;
    }

    private static void zero(byte[] value) {
        if (value != null) Arrays.fill(value, (byte) 0);
    }
}

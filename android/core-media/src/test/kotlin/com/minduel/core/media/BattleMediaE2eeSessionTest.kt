package com.minduel.core.media

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

public class BattleMediaE2eeSessionTest {
    @Test
    public fun acceptsRealP256EnvelopeAndDestroysOwnedKeyOnClose() {
        val battleId = UUID.randomUUID()
        val accountId = UUID.randomUUID()
        val session = BattleMediaE2eeSession.create()
        val envelope = serverWrap(battleId, accountId, session.publicKey)

        session.acceptEnvelope(battleId, accountId, envelope)
        assertTrue(session.hasMediaKeyInMemory())
        assertFalse(session.toString().contains(envelope))
        session.close()
        assertFalse(session.hasMediaKeyInMemory())
        assertTrue(runCatching { session.publicKey }.isFailure)
    }

    @Test
    public fun rejectsEnvelopeBoundToAnotherAuthenticatedAccount() {
        val battleId = UUID.randomUUID()
        val intendedAccount = UUID.randomUUID()
        val session = BattleMediaE2eeSession.create()
        val envelope = serverWrap(battleId, intendedAccount, session.publicKey)
        assertTrue(runCatching { session.acceptEnvelope(battleId, UUID.randomUUID(), envelope) }.isFailure)
        session.close()
    }

    @Test
    public fun restartedProcessUsesANewEphemeralPublicKey() {
        val first = BattleMediaE2eeSession.create()
        val firstPublic = first.publicKey
        first.close()
        val restarted = BattleMediaE2eeSession.create()
        assertTrue(firstPublic != restarted.publicKey)
        restarted.close()
    }

    private fun serverWrap(
        battleId: UUID,
        accountId: UUID,
        clientPublicText: String,
    ): String {
        val decoder = Base64.getUrlDecoder()
        val clientPublic =
            KeyFactory.getInstance("EC").generatePublic(
                X509EncodedKeySpec(decoder.decode(clientPublicText.removePrefix("p256."))),
            )
        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"))
        val server = generator.generateKeyPair()
        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(server.private)
        agreement.doPhase(clientPublic, true)
        val shared = agreement.generateSecret()
        val salt = ByteArray(32).also(SecureRandom()::nextBytes)
        val iv = ByteArray(12).also(SecureRandom()::nextBytes)
        val wrappingKey =
            hkdf(
                shared,
                salt,
                "minduel-livekit-e2ee-wrap-v2:$battleId:$accountId".toByteArray(StandardCharsets.UTF_8),
            )
        val mediaKey =
            KeyGenerator
                .getInstance("AES")
                .apply { init(256) }
                .generateKey()
                .encoded
        val fingerprint = MessageDigest.getInstance("SHA-256").digest(clientPublic.encoded)
        val aad =
            "v2:$battleId:$accountId:${Base64.getUrlEncoder().withoutPadding().encodeToString(fingerprint)}"
                .toByteArray(StandardCharsets.UTF_8)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(wrappingKey, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD(aad)
        val ciphertext = cipher.doFinal(mediaKey)
        val encoder = Base64.getUrlEncoder().withoutPadding()
        return listOf(
            "v2",
            encoder.encodeToString(server.public.encoded),
            encoder.encodeToString(salt),
            encoder.encodeToString(iv),
            encoder.encodeToString(ciphertext),
        ).joinToString(".")
    }

    private fun hkdf(
        input: ByteArray,
        salt: ByteArray,
        info: ByteArray,
    ): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(salt, "HmacSHA256"))
        val prk = mac.doFinal(input)
        mac.init(SecretKeySpec(prk, "HmacSHA256"))
        mac.update(info)
        mac.update(1.toByte())
        return mac.doFinal()
    }
}

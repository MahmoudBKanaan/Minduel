package com.minduel.core.media

import io.livekit.android.e2ee.BaseKeyProvider
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Arrays
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Process-scoped participant key agreement for LiveKit application E2EE.
 *
 * The private P-256 key and unwrapped media key never leave this object or enter persistent
 * Android storage. A new instance is created after process restart; the authenticated media-grant
 * endpoint rewraps the still-active battle key for its new public key only after eligibility is
 * rechecked.
 */
public class BattleMediaE2eeSession private constructor(
    private var clientKeyPair: KeyPair?,
    private val secureRandom: SecureRandom,
) : AutoCloseable {
    private var mediaKey: ByteArray? = null
    private val installedProviders: MutableSet<BaseKeyProvider> = linkedSetOf()
    private var closed: Boolean = false

    public val publicKey: String
        get() {
            check(!closed) { "E2EE session is closed" }
            val encoded = checkNotNull(clientKeyPair).public.encoded
            return CLIENT_KEY_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(encoded)
        }

    /** Decrypts a server envelope bound to this battle, account, and client public key. */
    public fun acceptEnvelope(
        battleId: UUID,
        accountId: UUID,
        envelope: String,
    ) {
        check(!closed) { "E2EE session is closed" }
        val parts = envelope.split('.')
        require(parts.size == 5 && parts[0] == ENVELOPE_VERSION) { "Unsupported E2EE envelope" }

        val decoder = Base64.getUrlDecoder()
        val serverPublic = decodeServerPublicKey(decoder.decode(parts[1]))
        val salt = decoder.decode(parts[2])
        val iv = decoder.decode(parts[3])
        val ciphertext = decoder.decode(parts[4])
        require(salt.size == HKDF_SALT_BYTES && iv.size == GCM_IV_BYTES) { "Invalid E2EE envelope" }
        require(ciphertext.size == MEDIA_KEY_BYTES + GCM_TAG_BYTES) { "Invalid E2EE envelope" }

        var sharedSecret: ByteArray? = null
        var wrappingKey: ByteArray? = null
        try {
            val pair = checkNotNull(clientKeyPair)
            sharedSecret = agree(pair.private, serverPublic)
            wrappingKey = hkdfSha256(sharedSecret, salt, info(battleId, accountId), MEDIA_KEY_BYTES)
            val cipher = Cipher.getInstance(AES_GCM)
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(wrappingKey, AES),
                GCMParameterSpec(GCM_TAG_BITS, iv),
            )
            cipher.updateAAD(aad(battleId, accountId, pair.public.encoded))
            val unwrapped = cipher.doFinal(ciphertext)
            require(unwrapped.size == MEDIA_KEY_BYTES) { "Invalid media key" }
            zero(mediaKey)
            mediaKey = unwrapped
        } finally {
            zero(sharedSecret)
            zero(wrappingKey)
        }
    }

    /** Installs the battle key into LiveKit's shared-key frame cryptor. */
    public fun installInto(provider: BaseKeyProvider) {
        check(!closed) { "E2EE session is closed" }
        val key = checkNotNull(mediaKey) { "E2EE envelope has not been accepted" }
        val liveKitKey = Base64.getUrlEncoder().withoutPadding().encodeToString(key)
        check(provider.setSharedKey(liveKitKey, 0)) { "LiveKit rejected E2EE shared key" }
        installedProviders += provider
    }

    public fun hasMediaKeyInMemory(): Boolean = mediaKey != null && !closed

    /**
     * Best-effort key destruction: overwrite LiveKit providers, zero owned byte arrays, and release
     * the process-held private-key reference. No key is written to DataStore, Room, logs, or files.
     */
    override fun close() {
        if (closed) return
        val replacement = ByteArray(MEDIA_KEY_BYTES).also(secureRandom::nextBytes)
        val replacementText = Base64.getUrlEncoder().withoutPadding().encodeToString(replacement)
        installedProviders.forEach { provider -> provider.setSharedKey(replacementText, 0) }
        zero(replacement)
        installedProviders.clear()
        zero(mediaKey)
        mediaKey = null
        clientKeyPair = null
        closed = true
    }

    override fun toString(): String = "BattleMediaE2eeSession(REDACTED)"

    public companion object {
        public const val CLIENT_KEY_PREFIX: String = "p256."
        public const val ENVELOPE_VERSION: String = "v2"
        private const val AES: String = "AES"
        private const val AES_GCM: String = "AES/GCM/NoPadding"
        private const val HMAC_SHA_256: String = "HmacSHA256"
        private const val CURVE: String = "secp256r1"
        private const val HKDF_SALT_BYTES: Int = 32
        private const val GCM_IV_BYTES: Int = 12
        private const val GCM_TAG_BYTES: Int = 16
        private const val GCM_TAG_BITS: Int = 128
        private const val MEDIA_KEY_BYTES: Int = 32
        private val INFO_PREFIX: ByteArray = "minduel-livekit-e2ee-wrap-v2".toByteArray(StandardCharsets.UTF_8)

        public fun create(secureRandom: SecureRandom = SecureRandom()): BattleMediaE2eeSession {
            val generator = KeyPairGenerator.getInstance("EC")
            generator.initialize(ECGenParameterSpec(CURVE), secureRandom)
            return BattleMediaE2eeSession(generator.generateKeyPair(), secureRandom)
        }

        private fun decodeServerPublicKey(encoded: ByteArray): PublicKey =
            KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(encoded))

        private fun agree(
            privateKey: PrivateKey,
            publicKey: PublicKey,
        ): ByteArray {
            val agreement = KeyAgreement.getInstance("ECDH")
            agreement.init(privateKey)
            agreement.doPhase(publicKey, true)
            return agreement.generateSecret()
        }

        private fun aad(
            battleId: UUID,
            accountId: UUID,
            clientPublicKey: ByteArray,
        ): ByteArray {
            val fingerprint = MessageDigest.getInstance("SHA-256").digest(clientPublicKey)
            val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(fingerprint)
            return "$ENVELOPE_VERSION:$battleId:$accountId:$encoded".toByteArray(StandardCharsets.UTF_8)
        }

        private fun info(
            battleId: UUID,
            accountId: UUID,
        ): ByteArray = INFO_PREFIX + ":$battleId:$accountId".toByteArray(StandardCharsets.UTF_8)

        private fun hkdfSha256(
            inputKey: ByteArray,
            salt: ByteArray,
            info: ByteArray,
            length: Int,
        ): ByteArray {
            val mac = Mac.getInstance(HMAC_SHA_256)
            mac.init(SecretKeySpec(salt, HMAC_SHA_256))
            val pseudoRandomKey = mac.doFinal(inputKey)
            val output = ByteArray(length)
            var previous = ByteArray(0)
            var offset = 0
            var counter = 1
            try {
                while (offset < length) {
                    mac.init(SecretKeySpec(pseudoRandomKey, HMAC_SHA_256))
                    mac.update(previous)
                    mac.update(info)
                    mac.update(counter++.toByte())
                    val block = mac.doFinal()
                    val copied = minOf(block.size, length - offset)
                    block.copyInto(output, offset, 0, copied)
                    offset += copied
                    zero(previous)
                    previous = block
                }
                return output
            } finally {
                zero(previous)
                zero(pseudoRandomKey)
            }
        }

        private fun zero(bytes: ByteArray?) {
            if (bytes != null) Arrays.fill(bytes, 0.toByte())
        }
    }
}

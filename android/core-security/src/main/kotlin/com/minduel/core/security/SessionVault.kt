package com.minduel.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

public data class SessionTokens(
    val accessToken: String,
    val refreshToken: String,
    val sessionId: String,
)

public class SessionVault(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(PreferencesName, Context.MODE_PRIVATE)

    public fun save(tokens: SessionTokens): Unit {
        val plainText = listOf(tokens.accessToken, tokens.refreshToken, tokens.sessionId)
            .joinToString(".") { value -> Base64.encodeToString(value.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP) }
        val cipher = Cipher.getInstance(Transformation)
        cipher.init(Cipher.ENCRYPT_MODE, encryptionKey())
        val encrypted = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
        preferences.edit()
            .putString(CiphertextKey, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .putString(IvKey, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .apply()
    }

    public fun load(): SessionTokens? = runCatching {
        val encrypted = Base64.decode(preferences.getString(CiphertextKey, null), Base64.NO_WRAP)
        val iv = Base64.decode(preferences.getString(IvKey, null), Base64.NO_WRAP)
        val cipher = Cipher.getInstance(Transformation)
        cipher.init(Cipher.DECRYPT_MODE, encryptionKey(), GCMParameterSpec(128, iv))
        val parts = String(cipher.doFinal(encrypted), StandardCharsets.UTF_8).split('.')
        require(parts.size == 3)
        SessionTokens(
            accessToken = String(Base64.decode(parts[0], Base64.NO_WRAP), StandardCharsets.UTF_8),
            refreshToken = String(Base64.decode(parts[1], Base64.NO_WRAP), StandardCharsets.UTF_8),
            sessionId = String(Base64.decode(parts[2], Base64.NO_WRAP), StandardCharsets.UTF_8),
        )
    }.getOrNull()

    public fun clear(): Unit {
        preferences.edit().clear().apply()
    }

    private fun encryptionKey(): SecretKey {
        val keyStore = KeyStore.getInstance(SensitiveValuePolicy.AndroidKeystoreProvider).apply { load(null) }
        (keyStore.getKey(KeyAlias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, SensitiveValuePolicy.AndroidKeystoreProvider)
        generator.init(
            KeyGenParameterSpec.Builder(KeyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val PreferencesName: String = "minduel_session_vault"
        const val CiphertextKey: String = "encrypted_session"
        const val IvKey: String = "session_iv"
        const val KeyAlias: String = "minduel.session.aes.v1"
        const val Transformation: String = "AES/GCM/NoPadding"
    }
}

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

public data class StoredRefreshCredential(
    val refreshToken: String,
    val sessionId: String,
)

public class SessionVault(
    context: Context,
) {
    private val preferences = context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    @Volatile private var processAccessToken: String? = null

    @Synchronized
    public fun save(tokens: SessionTokens) {
        processAccessToken = tokens.accessToken
        saveRefreshCredential(tokens.refreshToken, tokens.sessionId)
    }

    @Synchronized
    public fun replace(tokens: SessionTokens): Unit = save(tokens)

    public fun accessToken(): String? = processAccessToken

    public fun hasRefreshCredential(): Boolean = loadRefreshCredential() != null

    @Synchronized
    public fun loadRefreshCredential(): StoredRefreshCredential? =
        decryptParts()?.let { parts ->
            when (parts.size) {
                CURRENT_PART_COUNT -> StoredRefreshCredential(parts[0], parts[1])
                LEGACY_PART_COUNT ->
                    StoredRefreshCredential(parts[1], parts[2]).also {
                        // Rewrite the legacy three-part record immediately so a disk-restored access token is removed.
                        saveRefreshCredential(it.refreshToken, it.sessionId)
                    }
                else -> null
            }
        }

    public fun load(): SessionTokens? {
        val accessToken = processAccessToken
        val refresh = loadRefreshCredential()
        return if (accessToken != null && refresh != null) {
            SessionTokens(accessToken, refresh.refreshToken, refresh.sessionId)
        } else {
            null
        }
    }

    private fun saveRefreshCredential(
        refreshToken: String,
        sessionId: String,
    ) {
        val plainText =
            listOf(refreshToken, sessionId)
                .joinToString(".") { value -> Base64.encodeToString(value.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP) }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, encryptionKey())
        val encrypted = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
        preferences
            .edit()
            .putString(CIPHERTEXT_KEY, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .putString(IV_KEY, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .apply()
    }

    private fun decryptParts(): List<String>? =
        runCatching {
            val encrypted = Base64.decode(preferences.getString(CIPHERTEXT_KEY, null), Base64.NO_WRAP)
            val iv = Base64.decode(preferences.getString(IV_KEY, null), Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, encryptionKey(), GCMParameterSpec(128, iv))
            val parts = String(cipher.doFinal(encrypted), StandardCharsets.UTF_8).split('.')
            require(parts.size in setOf(CURRENT_PART_COUNT, LEGACY_PART_COUNT))
            parts.map { String(Base64.decode(it, Base64.NO_WRAP), StandardCharsets.UTF_8) }
        }.getOrNull()

    @Synchronized
    public fun clear() {
        processAccessToken = null
        preferences.edit().clear().apply()
    }

    private fun encryptionKey(): SecretKey {
        val keyStore = KeyStore.getInstance(SensitiveValuePolicy.ANDROID_KEYSTORE_PROVIDER).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, SensitiveValuePolicy.ANDROID_KEYSTORE_PROVIDER)
        generator.init(
            KeyGenParameterSpec
                .Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val PREFERENCES_NAME: String = "minduel_session_vault"
        const val CIPHERTEXT_KEY: String = "encrypted_session"
        const val IV_KEY: String = "session_iv"
        const val KEY_ALIAS: String = "minduel.session.aes.v1"
        const val TRANSFORMATION: String = "AES/GCM/NoPadding"
        const val CURRENT_PART_COUNT: Int = 2
        const val LEGACY_PART_COUNT: Int = 3
    }
}

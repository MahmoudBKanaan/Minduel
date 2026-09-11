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

public data class StoredLoginCredentials(
    val email: String,
    val password: String,
)

/** Stores the last successful password login separately from the revocable session. */
public class LoginCredentialVault(
    context: Context,
) {
    private val preferences = context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    /** Returns false if secure storage is unavailable; authentication must still be allowed to succeed. */
    @Synchronized
    public fun save(credentials: StoredLoginCredentials): Boolean =
        runCatching {
            require(credentials.email.isNotBlank())
            require(credentials.password.isNotEmpty())
            val plainText =
                listOf(credentials.email, credentials.password)
                    .joinToString(SEPARATOR) { value ->
                        Base64.encodeToString(value.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
                    }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, encryptionKey())
            val encrypted = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
            preferences
                .edit()
                .putString(CIPHERTEXT_KEY, Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .putString(IV_KEY, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
                .commit()
        }.getOrDefault(false)

    @Synchronized
    public fun load(): StoredLoginCredentials? =
        runCatching {
            val encryptedText = preferences.getString(CIPHERTEXT_KEY, null) ?: return null
            val ivText = preferences.getString(IV_KEY, null) ?: return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                encryptionKey(),
                GCMParameterSpec(GCM_TAG_LENGTH_BITS, Base64.decode(ivText, Base64.NO_WRAP)),
            )
            val plainText =
                String(
                    cipher.doFinal(Base64.decode(encryptedText, Base64.NO_WRAP)),
                    StandardCharsets.UTF_8,
                )
            val parts = plainText.split(SEPARATOR)
            require(parts.size == PART_COUNT)
            StoredLoginCredentials(
                email = String(Base64.decode(parts[0], Base64.NO_WRAP), StandardCharsets.UTF_8),
                password = String(Base64.decode(parts[1], Base64.NO_WRAP), StandardCharsets.UTF_8),
            ).also {
                require(it.email.isNotBlank())
                require(it.password.isNotEmpty())
            }
        }.getOrElse {
            // A restored ciphertext cannot be decrypted if its device-bound Keystore key was not restored.
            preferences.edit().clear().apply()
            null
        }

    @Synchronized
    public fun clear() {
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
        const val PREFERENCES_NAME: String = "minduel_login_credential_vault"
        const val CIPHERTEXT_KEY: String = "encrypted_login_credentials"
        const val IV_KEY: String = "login_credentials_iv"
        const val KEY_ALIAS: String = "minduel.login.credentials.aes.v1"
        const val TRANSFORMATION: String = "AES/GCM/NoPadding"
        const val SEPARATOR: String = "."
        const val GCM_TAG_LENGTH_BITS: Int = 128
        const val PART_COUNT: Int = 2
    }
}

package com.minduel.buildlogic

import java.io.File
import java.util.Properties

data class SigningCredentials(
    val storeFilePath: String,
    val storePassword: String,
    val keyAlias: String,
    val keyPassword: String,
)

data class SigningResolution(
    val credentials: SigningCredentials?,
    val missingKeys: Set<String>,
    val secretFileUnreadable: Boolean,
) {
    fun safeFailureMessage(): String = buildString {
        append("Release signing credentials are incomplete")
        if (missingKeys.isNotEmpty()) {
            append("; missing injected keys: ")
            append(missingKeys.sorted().joinToString(", "))
        }
        if (secretFileUnreadable) {
            append("; the injected secret file is absent or unreadable")
        }
        append(". Supply environment/Gradle properties or MINDUEL_SIGNING_SECRET_FILE.")
    }
}

object SigningCredentialsResolver {
    const val secretFileKey = "MINDUEL_SIGNING_SECRET_FILE"
    const val storeFileKey = "MINDUEL_SIGNING_STORE_FILE"
    const val storePasswordKey = "MINDUEL_SIGNING_STORE_PASSWORD"
    const val keyAliasKey = "MINDUEL_SIGNING_KEY_ALIAS"
    const val keyPasswordKey = "MINDUEL_SIGNING_KEY_PASSWORD"

    val requiredKeys = setOf(storeFileKey, storePasswordKey, keyAliasKey, keyPasswordKey)

    fun resolve(
        injectedValues: Map<String, String?>,
        secretFile: File?,
    ): SigningResolution {
        val secretFileUnreadable = secretFile != null && !secretFile.isFile
        val fileValues = if (secretFile?.isFile == true) {
            val properties = Properties().apply {
                secretFile.inputStream().use { stream -> load(stream) }
            }
            properties.stringPropertyNames().associateWith(properties::getProperty)
        } else {
            emptyMap()
        }
        val values = requiredKeys.associateWith { key ->
            injectedValues[key]?.trim()?.takeIf(String::isNotEmpty)
                ?: fileValues[key]?.trim()?.takeIf(String::isNotEmpty)
        }
        val missing = values.filterValues { it == null }.keys
        val credentials = if (missing.isEmpty()) {
            SigningCredentials(
                storeFilePath = requireNotNull(values[storeFileKey]),
                storePassword = requireNotNull(values[storePasswordKey]),
                keyAlias = requireNotNull(values[keyAliasKey]),
                keyPassword = requireNotNull(values[keyPasswordKey]),
            )
        } else {
            null
        }
        return SigningResolution(credentials, missing, secretFileUnreadable)
    }
}

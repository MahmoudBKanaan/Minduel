package com.minduel.core.security

import java.nio.file.Path
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LoginCredentialVaultSourceContractTest {
    @Test
    fun `login credentials use a dedicated Android Keystore encrypted vault`() {
        val source = Path.of("src/main/kotlin/com/minduel/core/security/LoginCredentialVault.kt").toFile().readText()

        assertTrue(source.contains("ANDROID_KEYSTORE_PROVIDER"))
        assertTrue(source.contains("AES/GCM/NoPadding"))
        assertTrue(source.contains("minduel_login_credential_vault"))
        assertTrue(source.contains("minduel.login.credentials.aes.v1"))
        assertFalse(source.contains("minduel_session_vault"))
    }
}

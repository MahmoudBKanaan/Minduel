package com.minduel.core.security

import java.nio.file.Path
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionVaultSourceContractTest {
    @Test
    fun `only refresh credentials are persisted under an Android Keystore key`() {
        val source = Path.of("src/main/kotlin/com/minduel/core/security/SessionVault.kt").toFile().readText()
        assertTrue(source.contains("listOf(refreshToken, sessionId)"))
        assertFalse(source.contains("listOf(tokens.accessToken"))
        assertTrue(source.contains("ANDROID_KEYSTORE_PROVIDER"))
        assertTrue(source.contains("AES/GCM/NoPadding"))
    }
}

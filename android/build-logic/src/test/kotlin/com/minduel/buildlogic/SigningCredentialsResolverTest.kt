package com.minduel.buildlogic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SigningCredentialsResolverTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `complete injected environment values resolve credentials`() {
        val result = SigningCredentialsResolver.resolve(completeValues(), secretFile = null)

        assertNotNull(result.credentials)
        assertEquals("upload", result.credentials?.keyAlias)
        assertFalse(result.secretFileUnreadable)
    }

    @Test
    fun `secret file resolves credentials without committing values`() {
        val secretFile = temporaryFolder.newFile("signing.properties").apply {
            writeText(completeValues().entries.joinToString("\n") { "${it.key}=${it.value}" })
        }

        val result = SigningCredentialsResolver.resolve(emptyMap(), secretFile)

        assertNotNull(result.credentials)
        assertEquals("upload.jks", result.credentials?.storeFilePath)
    }

    @Test
    fun `injected values override secret file values`() {
        val secretFile = temporaryFolder.newFile("signing.properties").apply {
            writeText(completeValues().entries.joinToString("\n") { "${it.key}=${it.value}" })
        }

        val result = SigningCredentialsResolver.resolve(
            mapOf(SigningCredentialsResolver.keyAliasKey to "rotated-upload"),
            secretFile,
        )

        assertEquals("rotated-upload", result.credentials?.keyAlias)
    }

    @Test
    fun `missing credential prevents release signing resolution`() {
        val values = completeValues() - SigningCredentialsResolver.keyPasswordKey

        val result = SigningCredentialsResolver.resolve(values, secretFile = null)

        assertNull(result.credentials)
        assertEquals(setOf(SigningCredentialsResolver.keyPasswordKey), result.missingKeys)
    }

    @Test
    fun `failure message never contains injected secret values`() {
        val result = SigningCredentialsResolver.resolve(
            mapOf(SigningCredentialsResolver.storePasswordKey to "do-not-log-this"),
            secretFile = null,
        )

        assertFalse(result.safeFailureMessage().contains("do-not-log-this"))
    }

    private fun completeValues() = mapOf(
        SigningCredentialsResolver.storeFileKey to "upload.jks",
        SigningCredentialsResolver.storePasswordKey to "store-secret",
        SigningCredentialsResolver.keyAliasKey to "upload",
        SigningCredentialsResolver.keyPasswordKey to "key-secret",
    )
}

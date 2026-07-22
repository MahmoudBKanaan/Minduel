package com.minduel.buildlogic

import java.nio.file.Path
import kotlin.io.path.readText
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseSigningPolicyContractTest {
    private val applicationConvention = Path.of(
        "src/main/kotlin/com/minduel/buildlogic/MinduelAndroidApplicationConventionPlugin.kt",
    ).readText()

    @Test
    fun `release tasks fail when signing credentials are incomplete`() {
        assertTrue(applicationConvention.contains("name.contains(\"release\", ignoreCase = true)"))
        assertTrue(applicationConvention.contains("throw GradleException(signingResolution.safeFailureMessage())"))
        assertTrue(applicationConvention.contains("if (!storeFile.isFile)"))
    }

    @Test
    fun `release signing has no literal credentials`() {
        assertTrue(applicationConvention.contains("providers.environmentVariable"))
        assertTrue(applicationConvention.contains("providers.gradleProperty"))
        assertFalse(applicationConvention.contains(Regex("storePassword\\s*=\\s*\"")))
        assertFalse(applicationConvention.contains(Regex("keyPassword\\s*=\\s*\"")))
    }
}

package com.minduel.buildlogic

import java.nio.file.Path
import kotlin.io.path.readText
import org.junit.Assert.assertTrue
import org.junit.Test

class QualityToolingContractTest {
    private val sourceRoot = Path.of("src/main/kotlin/com/minduel/buildlogic")
    private val quality = sourceRoot.resolve("MinduelQualityConventionPlugin.kt").readText()
    private val application = sourceRoot.resolve("MinduelAndroidApplicationConventionPlugin.kt").readText()
    private val library = sourceRoot.resolve("MinduelAndroidLibraryConventionPlugin.kt").readText()
    private val rootBuild = Path.of("../build.gradle.kts").readText()
    private val versionCatalog = Path.of("../gradle/libs.versions.toml").readText()

    @Test
    fun `quality convention applies Detekt and Ktlint`() {
        assertTrue(quality.contains("dev.detekt"))
        assertTrue(quality.contains("org.jlleitschuh.gradle.ktlint"))
        assertTrue(quality.contains("ignoreFailures.set(false)"))
    }

    @Test
    fun `Android lint fails on warnings and emits machine readable reports`() {
        listOf(application, library).forEach { convention ->
            assertTrue(convention.contains("abortOnError = true"))
            assertTrue(convention.contains("warningsAsErrors = true"))
            assertTrue(convention.contains("sarifReport = true"))
            // Ticket 2318 / KB §34 — prohibit user-facing hard-coded strings
            assertTrue(convention.contains("HardcodedText"))
            assertTrue(convention.contains("error += setOf(\"HardcodedText\")"))
        }
    }

    @Test
    fun `dependency analysis and binary compatibility validation are configured`() {
        assertTrue(rootBuild.contains("alias(libs.plugins.dependency.analysis)"))
        assertTrue(rootBuild.contains("alias(libs.plugins.binary.compatibility.validator)"))
        assertTrue(rootBuild.contains("dependencyAnalysis"))
        assertTrue(rootBuild.contains("apiValidation"))
        assertTrue(versionCatalog.contains("dependencyAnalysis = \"3.17.0\""))
        assertTrue(versionCatalog.contains("binaryCompatibilityValidator = \"0.18.0\""))
    }
}

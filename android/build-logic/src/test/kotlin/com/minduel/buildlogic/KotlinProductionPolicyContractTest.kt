package com.minduel.buildlogic

import java.nio.file.Path
import kotlin.io.path.readText
import org.junit.Assert.assertTrue
import org.junit.Test

class KotlinProductionPolicyContractTest {
    private val sourceRoot = Path.of("src/main/kotlin/com/minduel/buildlogic")
    private val policy = sourceRoot.resolve("KotlinProductionPolicy.kt").readText()
    private val application = sourceRoot
        .resolve("MinduelAndroidApplicationConventionPlugin.kt")
        .readText()
    private val androidLibrary = sourceRoot
        .resolve("MinduelAndroidLibraryConventionPlugin.kt")
        .readText()
    private val kotlinLibrary = sourceRoot
        .resolve("MinduelKotlinLibraryConventionPlugin.kt")
        .readText()

    @Test
    fun `core module identity covers flattened and nested logical paths`() {
        assertTrue(policy.contains("path == \":core-common\""))
        assertTrue(policy.contains("path.startsWith(\":core:\")"))
    }

    @Test
    fun `Android and Kotlin core conventions enable explicit API`() {
        assertTrue(application.contains("if (isCoreModule()) explicitApi()"))
        assertTrue(androidLibrary.contains("if (isCoreModule()) explicitApi()"))
        assertTrue(kotlinLibrary.contains("if (isCoreModule()) explicitApi()"))
    }

    @Test
    fun `production compilation treats warnings as errors but test compilation does not`() {
        assertTrue(policy.contains("!name.contains(\"test\", ignoreCase = true)"))
        assertTrue(policy.contains("compilerOptions.allWarningsAsErrors.set(true)"))
    }

    @Test
    fun `Kotlin and Java bytecode target Java 25`() {
        assertTrue(policy.contains("JvmTarget.JVM_25"))
        assertTrue(application.contains("targetCompatibility = JavaVersion.VERSION_25"))
        assertTrue(androidLibrary.contains("targetCompatibility = JavaVersion.VERSION_25"))
        assertTrue(kotlinLibrary.contains("jvmToolchain(25)"))
    }
}

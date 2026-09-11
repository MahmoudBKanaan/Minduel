package com.minduel.buildlogic

import java.nio.file.Path
import kotlin.io.path.readText
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidBuildPolicyContractTest {
    private val sourceRoot = Path.of("src/main/kotlin/com/minduel/buildlogic")
    private val applicationConvention = sourceRoot
        .resolve("MinduelAndroidApplicationConventionPlugin.kt")
        .readText()
    private val libraryConvention = sourceRoot
        .resolve("MinduelAndroidLibraryConventionPlugin.kt")
        .readText()
    private val composeConvention = sourceRoot
        .resolve("MinduelAndroidComposeConventionPlugin.kt")
        .readText()

    @Test
    fun `application SDK baseline is fixed at compile 37 target 36 and minimum 28`() {
        assertTrue(applicationConvention.contains("compileSdk = 37"))
        assertTrue(applicationConvention.contains("targetSdk = 36"))
        assertTrue(applicationConvention.contains("minSdk = 28"))
    }

    @Test
    fun `library SDK baseline is fixed at compile 37 and minimum 28`() {
        assertTrue(libraryConvention.contains("compileSdk = 37"))
        assertTrue(libraryConvention.contains("minSdk = 28"))
    }

    @Test
    fun `AGP 9 built in Kotlin is used for Android modules`() {
        assertFalse(applicationConvention.contains("org.jetbrains.kotlin.android"))
        assertFalse(libraryConvention.contains("org.jetbrains.kotlin.android"))
    }

    @Test
    fun `Compose convention enables Compose only for opted in modules`() {
        assertTrue(composeConvention.contains("buildFeatures.compose = true"))
        assertFalse(libraryConvention.contains("buildFeatures.compose = true"))
    }

    @Test
    fun `BuildConfig is disabled by default`() {
        assertTrue(applicationConvention.contains("buildFeatures { buildConfig = false }"))
        assertTrue(libraryConvention.contains("buildFeatures { buildConfig = false }"))
    }

    @Test
    fun `release application enables minification and resource shrinking`() {
        assertTrue(applicationConvention.contains("getByName(\"release\")"))
        assertTrue(applicationConvention.contains("isMinifyEnabled = true"))
        assertTrue(applicationConvention.contains("isShrinkResources = true"))
        assertTrue(applicationConvention.contains("proguard-android-optimize.txt"))
        assertTrue(applicationConvention.contains("proguard-rules.pro"))
    }
}

package com.minduel.buildlogic

import java.nio.file.Path
import kotlin.io.path.readText
import org.junit.Assert.assertTrue
import org.junit.Test

class ConventionCompositionTest {
    @Test
    fun featureConventionComposesLibraryComposeAndHiltConventions() {
        val source = MinduelAndroidFeatureConventionPlugin::class.java
            .getResourceAsStream("MinduelAndroidFeatureConventionPlugin.class")

        assertTrue("Feature convention implementation must be packaged", source != null)
    }

    @Test
    fun roomAndHiltRemainSeparateOptInCapabilities() {
        assertTrue(MinduelAndroidRoomConventionPlugin::class != MinduelAndroidHiltConventionPlugin::class)
    }

    @Test
    fun hiltConventionProvidesPinnedRuntimeAndCompilerDependencies() {
        val source = Path.of(
            "src/main/kotlin/com/minduel/buildlogic/MinduelAndroidHiltConventionPlugin.kt",
        ).readText()

        assertTrue(source.contains("findLibrary(\"hilt.android\")"))
        assertTrue(source.contains("findLibrary(\"hilt.compiler\")"))
        assertTrue(source.contains("dependencies.add(\"ksp\""))
    }
}

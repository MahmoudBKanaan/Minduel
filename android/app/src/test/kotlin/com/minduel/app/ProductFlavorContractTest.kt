package com.minduel.app

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.extension
import kotlin.io.path.invariantSeparatorsPathString
import kotlin.io.path.readText
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductFlavorContractTest {
    private val projectDir = Path.of("")
    private val buildScript = projectDir.resolve("build.gradle.kts").readText()

    @Test
    fun `production and academic flavours use one distribution dimension`() {
        assertTrue(buildScript.contains("flavorDimensions += \"distribution\""))
        assertTrue(buildScript.contains("create(\"production\")"))
        assertTrue(buildScript.contains("create(\"academic\")"))
        assertTrue(buildScript.contains("applicationIdSuffix = \".academic\""))
    }

    @Test
    fun `flavour source sets contain no duplicated domain or data code`() {
        val forbidden = flavorKotlinFiles().filter { path ->
            val normalised = path.invariantSeparatorsPathString.lowercase()
            "/domain/" in normalised || "/data/" in normalised
        }

        assertTrue("Domain and data code must remain shared: $forbidden", forbidden.isEmpty())
    }

    @Test
    fun `optional flavour Activity wrappers exist only in academic`() {
        val disallowedActivities = flavorKotlinFiles()
            .filterNot { "src/academic/" in it.invariantSeparatorsPathString }
            .filter { it.readText().contains(Regex("class\\s+\\w+Activity\\b")) }

        assertTrue("Activity wrappers outside src/academic: $disallowedActivities", disallowedActivities.isEmpty())
    }

    @Test
    fun `flavour manifests do not redefine shared application components`() {
        listOf("production", "academic").forEach { flavor ->
            val manifest = projectDir.resolve("src/$flavor/AndroidManifest.xml").readText()
            assertFalse(manifest.contains("<application"))
            assertFalse(manifest.contains("<activity"))
        }
    }

    private fun flavorKotlinFiles(): List<Path> = listOf("production", "academic")
        .flatMap { flavor ->
            val root = projectDir.resolve("src/$flavor")
            Files.walk(root).use { paths ->
                paths.filter { Files.isRegularFile(it) && it.extension == "kt" }.toList()
            }
        }
}

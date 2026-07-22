package com.minduel.core.testing

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.name
import kotlin.io.path.readText
import org.junit.Assert.assertTrue
import org.junit.Test

class ModuleDependencyTest {
    private val androidRoot = Path.of("..").toAbsolutePath().normalize()
    private val projectDependency = Regex("project\\(\\s*\"(:[^\"]+)\"\\s*\\)")

    @Test
    fun `feature modules depend on core modules only`() {
        val violations = featureBuildFiles().flatMap { buildFile ->
            projectDependency.findAll(buildFile.readText())
                .map { it.groupValues[1] }
                .filterNot { dependency ->
                    dependency == ":core-common" || dependency.startsWith(":core:")
                }
                .map { dependency -> "${buildFile.parent.name} -> $dependency" }
                .toList()
        }

        assertTrue("Prohibited feature dependency edges: ${violations.joinToString()}", violations.isEmpty())
    }

    @Test
    fun `feature modules have no feature to feature edges`() {
        val violations = featureBuildFiles().flatMap { buildFile ->
            projectDependency.findAll(buildFile.readText())
                .map { it.groupValues[1] }
                .filter { it.startsWith(":feature:") }
                .map { dependency -> "${buildFile.parent.name} -> $dependency" }
                .toList()
        }

        assertTrue("Feature-to-feature dependencies: ${violations.joinToString()}", violations.isEmpty())
    }

    private fun featureBuildFiles(): List<Path> = Files.list(androidRoot).use { paths ->
        paths.filter { Files.isDirectory(it) && it.fileName.toString().startsWith("feature-") }
            .map { it.resolve("build.gradle.kts") }
            .filter { Files.isRegularFile(it) }
            .toList()
    }
}

package com.minduel.app

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.extension
import kotlin.io.path.readText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MainActivityContractTest {
    private val productionKotlin = Path.of("src/main/kotlin")

    @Test
    fun `MainActivity calls MinduelApp from setContent`() {
        val source = productionKotlin
            .resolve("com/minduel/app/MainActivity.kt")
            .readText()

        assertTrue(source.contains("class MainActivity : ComponentActivity()"))
        assertTrue(source.contains("setContent {\n            MinduelApp()\n        }"))
    }

    @Test
    fun `MainActivity is the only production Activity`() {
        val activityClasses = Files.walk(productionKotlin).use { paths ->
            paths.filter { Files.isRegularFile(it) && it.extension == "kt" }
                .map { it.readText() }
                .filter { it.contains(": ComponentActivity()") || it.contains(": Activity()") }
                .toList()
        }

        assertEquals(1, activityClasses.size)
        assertTrue(activityClasses.single().contains("class MainActivity"))
    }
}

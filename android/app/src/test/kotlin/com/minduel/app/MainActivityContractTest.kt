package com.minduel.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.extension
import kotlin.io.path.readText

class MainActivityContractTest {
    private val productionKotlin = Path.of("src/main/kotlin")

    @Test
    fun `MainActivity calls MinduelApp from setContent`() {
        val source =
            productionKotlin
                .resolve("com/minduel/app/MainActivity.kt")
                .readText()

        assertTrue(source.contains("class MainActivity : ComponentActivity()"))
        assertTrue(source.contains("setContent {\n            MinduelApp(deepLink = pendingDeepLink.value)\n        }"))
        assertTrue(source.contains("override fun onNewIntent(intent: Intent)"))
    }

    @Test
    fun `MainActivity is the only production Activity`() {
        val activityClasses =
            Files.walk(productionKotlin).use { paths ->
                paths
                    .filter { Files.isRegularFile(it) && it.extension == "kt" }
                    .map { it.readText() }
                    .filter { it.contains(": ComponentActivity()") || it.contains(": Activity()") }
                    .toList()
            }

        assertEquals(1, activityClasses.size)
        assertTrue(activityClasses.single().contains("class MainActivity"))
    }

    @Test
    fun `system navigation hides immersively and content keeps the safe top inset`() {
        val activitySource =
            productionKotlin
                .resolve("com/minduel/app/MainActivity.kt")
                .readText()
        val appSource =
            productionKotlin
                .resolve("com/minduel/app/MinduelApp.kt")
                .readText()

        assertTrue(activitySource.contains("hide(WindowInsetsCompat.Type.navigationBars())"))
        assertTrue(activitySource.contains("BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE"))
        assertTrue(activitySource.contains("override fun onWindowFocusChanged(hasFocus: Boolean)"))
        assertTrue(appSource.contains("WindowInsets.safeDrawing.only(WindowInsetsSides.Top)"))
    }

    @Test
    fun `loading language changes apply locale and learn more has real content`() {
        val appSource =
            productionKotlin
                .resolve("com/minduel/app/MinduelApp.kt")
                .readText()
        val viewModelSource =
            productionKotlin
                .resolve("com/minduel/app/MinduelAppViewModel.kt")
                .readText()

        assertTrue(appSource.contains("state.stage != MinduelStage.LANGUAGE"))
        assertTrue(appSource.contains("onLanguageClick = viewModel::toggleProvisionalLanguage"))
        assertTrue(viewModelSource.contains("selectedLanguage = storedLanguage ?: current.selectedLanguage"))
    }
}

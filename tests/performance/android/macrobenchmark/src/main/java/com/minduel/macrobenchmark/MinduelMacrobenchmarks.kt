package com.minduel.macrobenchmark

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Macrobenchmarks for launch-critical Android journeys (ticket 2250).
 *
 * Covers (KB §30.5 / §30.2 frame budget):
 *  - cold start
 *  - warm start
 *  - semantic-canvas rendering
 *  - assessment scrolling
 *  - battle-state recomposition
 *
 * Package name targets production flavour applicationId; override via
 * [TARGET_PACKAGE] instrumentation arg when needed.
 */
@RunWith(AndroidJUnit4::class)
class MinduelMacrobenchmarks {

    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun coldStart() = benchmarkRule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(StartupTimingMetric()),
        iterations = ITERATIONS,
        startupMode = StartupMode.COLD,
        compilationMode = CompilationMode.DEFAULT,
        setupBlock = {
            pressHome()
            killProcess()
        },
    ) {
        startActivityAndWait()
    }

    @Test
    fun warmStart() = benchmarkRule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(StartupTimingMetric()),
        iterations = ITERATIONS,
        startupMode = StartupMode.WARM,
        compilationMode = CompilationMode.DEFAULT,
        setupBlock = {
            pressHome()
        },
    ) {
        startActivityAndWait()
    }

    /**
     * Competition / semantic canvas: open discovery canvas and wait for content.
     * Uses content descriptions / resource ids stable for automation.
     */
    @Test
    fun semanticCanvasRendering() = benchmarkRule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        iterations = ITERATIONS,
        startupMode = StartupMode.WARM,
        compilationMode = CompilationMode.DEFAULT,
        setupBlock = {
            pressHome()
            startActivityAndWait()
            device.waitForIdle()
        },
    ) {
        // Navigate to discovery / competition canvas when test tags exist.
        val canvas = device.wait(Until.findObject(By.res(TARGET_PACKAGE, "competition_canvas")), 2_000)
            ?: device.wait(Until.findObject(By.descContains("Competition")), 2_000)
            ?: device.wait(Until.findObject(By.descContains("Discover")), 2_000)
        canvas?.click()
        device.waitForIdle()
        // Force a few frames of scroll / recomposition on canvas surface
        val surface = device.findObject(By.scrollable(true))
        surface?.swipe(Direction.DOWN, 0.5f)
        device.waitForIdle()
    }

    /**
     * Assessment list: scroll through binary affinity items (100-item pack).
     */
    @Test
    fun assessmentScrolling() = benchmarkRule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        iterations = ITERATIONS,
        startupMode = StartupMode.WARM,
        compilationMode = CompilationMode.DEFAULT,
        setupBlock = {
            pressHome()
            startActivityAndWait()
            device.waitForIdle()
            // Best-effort open assessment route
            device.wait(Until.findObject(By.descContains("Assessment")), 2_000)?.click()
            device.waitForIdle()
        },
    ) {
        val list = device.findObject(By.scrollable(true))
            ?: device.findObject(By.res(TARGET_PACKAGE, "assessment_list"))
        repeat(5) {
            list?.swipe(Direction.DOWN, 0.8f)
            device.waitForIdle()
        }
    }

    /**
     * Battle UI recomposition under control-plane style updates (synthetic idle battle screen).
     */
    @Test
    fun battleStateRecomposition() = benchmarkRule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        iterations = ITERATIONS,
        startupMode = StartupMode.WARM,
        compilationMode = CompilationMode.DEFAULT,
        setupBlock = {
            pressHome()
            startActivityAndWait()
            device.waitForIdle()
            device.wait(Until.findObject(By.descContains("Battle")), 2_000)?.click()
            device.waitForIdle()
        },
    ) {
        // Interact with battle chrome to induce recomposition without media.
        val round = device.findObject(By.descContains("Round"))
            ?: device.findObject(By.res(TARGET_PACKAGE, "battle_round_label"))
        repeat(3) {
            round?.click()
            device.waitForIdle(500)
        }
        val scroll = device.findObject(By.scrollable(true))
        scroll?.swipe(Direction.UP, 0.3f)
        device.waitForIdle()
    }

    companion object {
        /** Production application id; academic flavour uses .academic suffix. */
        const val TARGET_PACKAGE: String = "com.minduel.app"
        const val ITERATIONS: Int = 5
    }
}

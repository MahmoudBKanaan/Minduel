package com.minduel.macrobenchmark

import android.content.Intent
import android.graphics.Point
import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Repeatable release-like benchmarks for the KB §30.5 Android journeys. */
@RunWith(AndroidJUnit4::class)
class MinduelMacrobenchmarks {
    @get:Rule val benchmarkRule = MacrobenchmarkRule()

    @Before fun configureUiAutomator() {
        Configurator.getInstance().setWaitForIdleTimeout(500)
    }

    @Test fun coldStart() = startup(StartupMode.COLD)

    @Test fun warmStart() = startup(StartupMode.WARM)

    @Test fun authenticationScrolling() = scrollJourney(ROUTE_AUTH)

    @Test fun discoveryCanvas() = gestureJourney(ROUTE_DISCOVERY) { surface ->
        surface.pinchOpen(0.5f, 20)
        val center = surface.visibleCenter
        surface.drag(Point(center.x - 220, center.y + 180), 20)
    }

    @Test fun historyScrolling() = scrollJourney(ROUTE_HISTORY)

    @Test fun assessmentScrolling() = scrollJourney(ROUTE_ASSESSMENT)

    @Test fun battleScrolling() = scrollJourney(ROUTE_BATTLE)

    private fun startup(mode: StartupMode) = benchmarkRule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(StartupTimingMetric()),
        iterations = ITERATIONS,
        startupMode = mode,
        compilationMode = CompilationMode.Partial(BaselineProfileMode.Require),
        setupBlock = { pressHome() },
    ) {
        startActivityAndWait()
    }

    private fun scrollJourney(route: String) =
        gestureJourney(route) { surface ->
            repeat(3) {
                surface.swipe(Direction.UP, 0.75f, 20)
                surface.swipe(Direction.DOWN, 0.75f, 20)
            }
        }

    private fun gestureJourney(route: String, gesture: (UiObject2) -> Unit) =
        benchmarkRule.measureRepeated(
            packageName = TARGET_PACKAGE,
            metrics = listOf(FrameTimingMetric()),
            iterations = ITERATIONS,
            startupMode = StartupMode.WARM,
            compilationMode = CompilationMode.Partial(BaselineProfileMode.Require),
            setupBlock = {
                pressHome()
                startActivityAndWait(performanceIntent(route))
                requireNotNull(device.wait(Until.findObject(By.pkg(TARGET_PACKAGE).depth(0)), SCREEN_TIMEOUT_MILLIS)) {
                    "Benchmark route '$route' did not expose its application window"
                }
            },
        ) {
            val surface = requireNotNull(device.findObject(By.pkg(TARGET_PACKAGE).depth(0)))
            gesture(surface)
            device.waitForIdle()
        }

    private fun performanceIntent(route: String): Intent = Intent().apply {
        setClassName(TARGET_PACKAGE, PERFORMANCE_ACTIVITY)
        putExtra(PERFORMANCE_ROUTE_EXTRA, route)
        addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    companion object {
        const val TARGET_PACKAGE = "com.minduel.benchmark"
        const val PERFORMANCE_ACTIVITY = "com.minduel.app.PerformanceActivity"
        const val PERFORMANCE_ROUTE_EXTRA = "com.minduel.app.performance.ROUTE"
        const val ROUTE_AUTH = "auth"
        const val ROUTE_DISCOVERY = "discovery"
        const val ROUTE_HISTORY = "history"
        const val ROUTE_ASSESSMENT = "assessment"
        const val ROUTE_BATTLE = "battle"
        const val ITERATIONS = 5
        const val SCREEN_TIMEOUT_MILLIS = 5_000L
    }
}

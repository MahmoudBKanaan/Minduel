package com.minduel.macrobenchmark

import android.content.Intent
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Generates reproducible profile sources for startup and Minduel's critical journeys. */
@RunWith(AndroidJUnit4::class)
class MinduelBaselineProfileGenerator {
    @get:Rule val baselineProfileRule = BaselineProfileRule()

    @Before fun configureUiAutomator() {
        Configurator.getInstance().setWaitForIdleTimeout(500)
    }

    @Test
    fun generateStartupProfile() = baselineProfileRule.collect(
        packageName = TARGET_PACKAGE,
        outputFilePrefix = "minduel-startup",
        includeInStartupProfile = true,
    ) {
        pressHome()
        startActivityAndWait(performanceIntent(ROUTE_AUTH))
    }

    @Test
    fun generateCriticalJourneyProfile() = baselineProfileRule.collect(
        packageName = TARGET_PACKAGE,
        outputFilePrefix = "minduel-critical-journeys",
    ) {
        journeys.forEach { route ->
            startActivityAndWait(performanceIntent(route))
            val surface = requireNotNull(device.wait(Until.findObject(By.pkg(TARGET_PACKAGE).depth(0)), SCREEN_TIMEOUT_MILLIS))
            surface.swipe(Direction.UP, 0.65f, 20)
            surface.swipe(Direction.DOWN, 0.65f, 20)
            pressHome()
        }
    }

    private fun performanceIntent(route: String): Intent = Intent().apply {
        setClassName(TARGET_PACKAGE, PERFORMANCE_ACTIVITY)
        putExtra(PERFORMANCE_ROUTE_EXTRA, route)
        addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private companion object {
        const val TARGET_PACKAGE = "com.minduel.benchmark"
        const val PERFORMANCE_ACTIVITY = "com.minduel.app.PerformanceActivity"
        const val PERFORMANCE_ROUTE_EXTRA = "com.minduel.app.performance.ROUTE"
        const val ROUTE_AUTH = "auth"
        const val SCREEN_TIMEOUT_MILLIS = 5_000L

        val journeys = listOf("auth", "discovery", "history", "assessment", "battle")
    }
}

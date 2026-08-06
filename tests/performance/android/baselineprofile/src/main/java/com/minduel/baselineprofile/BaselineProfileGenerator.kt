package com.minduel.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Generates baseline profiles for critical routes (ticket 2251).
 *
 * Routes (KB §8 / §21):
 *  - startup
 *  - home
 *  - assessment
 *  - competition discovery
 *  - battle
 *
 * Output is consumed by `:app` via profileinstaller / baseline profile plugin.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generateBaselineProfile() = rule.collect(
        packageName = TARGET_PACKAGE,
        maxIterations = 3,
        includeInStartupProfile = true,
    ) {
        // --- Startup ---
        pressHome()
        startActivityAndWait()
        device.waitForIdle()

        // --- Home ---
        device.wait(Until.findObject(By.descContains("Home")), 2_000)?.click()
        device.waitForIdle()

        // --- Assessment ---
        device.wait(Until.findObject(By.descContains("Assessment")), 2_000)?.click()
        device.waitForIdle()
        device.findObject(By.scrollable(true))?.swipe(
            androidx.test.uiautomator.Direction.DOWN,
            0.5f,
        )
        device.waitForIdle()
        device.pressBack()
        device.waitForIdle()

        // --- Competition discovery ---
        device.wait(Until.findObject(By.descContains("Discover")), 2_000)?.click()
            ?: device.wait(Until.findObject(By.descContains("Competition")), 2_000)?.click()
        device.waitForIdle()
        device.findObject(By.scrollable(true))?.swipe(
            androidx.test.uiautomator.Direction.DOWN,
            0.4f,
        )
        device.waitForIdle()
        device.pressBack()
        device.waitForIdle()

        // --- Battle route (entry / lobby chrome only; no live media) ---
        device.wait(Until.findObject(By.descContains("Battle")), 2_000)?.click()
            ?: device.wait(Until.findObject(By.descContains("Match")), 2_000)?.click()
        device.waitForIdle()
    }

    companion object {
        const val TARGET_PACKAGE: String = "com.minduel.app"

        /** Route ids documented for evidence / CI matrix (ticket 2251). */
        val ROUTES: List<String> = listOf(
            "startup",
            "home",
            "assessment",
            "competition_discovery",
            "battle",
        )
    }
}

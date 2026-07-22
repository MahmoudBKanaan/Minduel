package com.minduel.feature.matchmaking

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MatchmakingInstrumentedTest {
    @Test
    fun productionPackageAndThresholdAreStable() {
        assertEquals("com.minduel.feature.matchmaking", javaClass.packageName)
        assertEquals(0.62, MatchmakingObjective.minimumScore(30), 0.0)
    }
}


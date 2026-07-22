package com.minduel.feature.battle

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BattleInstrumentedTest {
    @Test
    fun modulePackageAndRoundCountAreStable() {
        assertEquals("com.minduel.feature.battle", javaClass.packageName)
        assertEquals(
            10,
            BattleProjection(
                battleId = "battle-1",
                serverSequence = 0,
                phase = BattlePhase.CONNECTING,
                roundNumber = 0,
            ).totalRounds,
        )
    }
}


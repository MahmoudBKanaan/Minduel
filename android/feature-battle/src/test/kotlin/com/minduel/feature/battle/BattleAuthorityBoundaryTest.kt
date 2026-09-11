package com.minduel.feature.battle
import org.junit.Assert.assertTrue
import org.junit.Test

class BattleAuthorityBoundaryTest {
    @Test fun commandRequiresIdempotencyKey() {
        val failure =
            runCatching {
                BattleCommand("battle-1", "", 0, BattleCommand.Type.MUTE)
            }
        assertTrue(failure.isFailure)
    }
}

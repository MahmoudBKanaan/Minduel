package com.minduel.app.architecture

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProcessRecoveryPolicyTest {
    @Test fun `accepts only recent safe identifier and cursor`() {
        val now = 2_000_000_000L
        assertTrue(ProcessRecoveryPolicy.accepts(LocalBattleRecovery("123e4567-e89b-12d3-a456-426614174000", 7, now - 1_000), now))
        assertFalse(ProcessRecoveryPolicy.accepts(LocalBattleRecovery("not-an-id", 7, now), now))
        assertFalse(ProcessRecoveryPolicy.accepts(LocalBattleRecovery("123e4567-e89b-12d3-a456-426614174000", -1, now), now))
        assertFalse(ProcessRecoveryPolicy.accepts(LocalBattleRecovery("123e4567-e89b-12d3-a456-426614174000", 7, 0), now))
    }
}

package com.minduel.feature.battle

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MatchResultUiStateTest {
    @Test
    fun resultActionsRequireAuthoritativeResultIdentity() {
        assertFalse(MatchResultUiState().canShare)
        assertFalse(MatchResultUiState(outcome = MatchOutcome.WIN).canShare)
        assertTrue(MatchResultUiState(battleId = "battle-1", outcome = MatchOutcome.WIN).canShare)
    }

    @Test
    fun rematchIsLockedWhileRequestIsInFlight() {
        assertTrue(MatchResultUiState(outcome = MatchOutcome.DRAW).canRematch)
        assertFalse(MatchResultUiState(outcome = MatchOutcome.DRAW, rematchSubmitting = true).canRematch)
    }
}

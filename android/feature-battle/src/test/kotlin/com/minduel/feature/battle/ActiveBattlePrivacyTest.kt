package com.minduel.feature.battle

import org.junit.Assert.assertFalse
import org.junit.Test

class ActiveBattlePrivacyTest {
    @Test
    fun activeUiStateCannotStoreHiddenEnforcementOutcome() {
        val fieldNames = BattleUiState::class.java.declaredFields.map { it.name.lowercase() }
        assertFalse(fieldNames.any { it.contains("strike") })
        assertFalse(fieldNames.any { it.contains("automaticloss") || it.contains("automatic_loss") })
        assertFalse(fieldNames.any { it.contains("disqualification") })
    }
}

package com.minduel.feature.safety

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafetyUiStateTest {
    @Test
    fun reportRequiresServerTargetAndReasonAndCannotBeResubmitted() {
        assertFalse(ReportUiState().canSubmit)
        assertTrue(ReportUiState(targetParticipantId = "participant-1", selectedReason = ReportReason.HARASSMENT).canSubmit)
        assertFalse(ReportUiState(targetParticipantId = "participant-1", selectedReason = ReportReason.HARASSMENT, submitted = true).canSubmit)
    }

    @Test
    fun appealRequiresEligibleServerActionAndStatement() {
        assertFalse(AppealUiState(eligible = true, statement = "Review this decision").canSubmit)
        assertTrue(AppealUiState(moderationActionId = "action-1", eligible = true, statement = "Review this decision").canSubmit)
        assertFalse(AppealUiState(moderationActionId = "action-1", eligible = true, statement = "Review this decision", submitting = true).canSubmit)
    }
}

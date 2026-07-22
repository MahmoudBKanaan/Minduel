package com.minduel.feature.safety

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SafetyCommandsTest {
    @Test
    fun `report is available after leaving a battle`() {
        val command = report(context = ReportContext.LEFT_BATTLE)

        assertEquals(ReportContext.LEFT_BATTLE, command.context)
    }

    @Test
    fun `optional blank report note is omitted`() {
        assertNull(report(note = "   ").normalisedNote)
    }

    @Test
    fun `report note is trimmed and NFKC normalised`() {
        assertEquals("ABC", report(note = "  ＡＢＣ  ").normalisedNote)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `report note rejects control characters`() {
        report(note = "unsafe\u0000note")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `report note rejects values over client boundary`() {
        report(note = "a".repeat(SubmitReportCommand.MAX_REPORT_NOTE_LENGTH + 1))
    }

    private fun report(
        context: ReportContext = ReportContext.ACTIVE_BATTLE,
        note: String? = null,
    ) = SubmitReportCommand(
        battleId = "battle-1",
        clientCommandId = "command-1",
        reason = ReportReasonId.HARASSMENT,
        context = context,
        note = note,
    )
}

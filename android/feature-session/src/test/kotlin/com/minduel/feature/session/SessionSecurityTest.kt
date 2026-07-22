package com.minduel.feature.session

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionSecurityTest {
    @Test
    fun `termination command carries server session and idempotency identifiers`() {
        val command = TerminateSessionCommand("session-2", "command-1")

        assertEquals("session-2", command.sessionId)
        assertEquals("command-1", command.clientCommandId)
    }

    @Test
    fun `already terminated response supports idempotent retry`() {
        val receipt = SessionTerminationReceipt(
            sessionId = "session-2",
            clientCommandId = "command-1",
            status = SessionTerminationStatus.ALREADY_TERMINATED,
            effectiveAtUtc = "2026-07-18T07:00:00Z",
        )

        assertEquals(SessionTerminationStatus.ALREADY_TERMINATED, receipt.status)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `active session requires UTC activity time`() {
        session(lastActiveAtUtc = "2026-07-18T10:00:00+03:00")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `dashboard permits at most one current session`() {
        SessionSecurityDashboard(
            activeSessions = listOf(session("one", current = true), session("two", current = true)),
            recentEvents = emptyList(),
        )
    }

    private fun session(
        id: String = "session-1",
        current: Boolean = false,
        lastActiveAtUtc: String = "2026-07-18T07:00:00Z",
    ) = ActiveSession(
        sessionId = id,
        deviceDisplayName = "Android device",
        platform = SessionPlatform.ANDROID,
        current = current,
        createdAtUtc = "2026-07-18T06:00:00Z",
        lastActiveAtUtc = lastActiveAtUtc,
    )
}

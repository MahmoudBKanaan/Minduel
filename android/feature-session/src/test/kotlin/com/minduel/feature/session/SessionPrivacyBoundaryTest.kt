package com.minduel.feature.session

import org.junit.Assert.assertFalse
import org.junit.Test

class SessionPrivacyBoundaryTest {
    @Test
    fun `active session projection excludes credentials and precise location`() {
        val fields = ActiveSession::class.java.declaredFields.map { it.name.lowercase() }

        listOf("accesstoken", "refreshtoken", "providertoken", "password", "ipaddress", "latitude", "longitude")
            .forEach { prohibited ->
                assertFalse("Session projection exposes $prohibited", fields.any { prohibited in it })
            }
    }

    @Test
    fun `security event projection excludes raw security payloads`() {
        val fields = RecentSecurityEvent::class.java.declaredFields.map { it.name.lowercase() }

        listOf("payload", "token", "stacktrace", "privateidentity")
            .forEach { prohibited ->
                assertFalse("Security event exposes $prohibited", fields.any { prohibited in it })
            }
    }

    @Test(expected = IllegalArgumentException::class)
    fun `dashboard rejects duplicate sessions`() {
        val session = ActiveSession(
            sessionId = "session-1",
            deviceDisplayName = "Android device",
            platform = SessionPlatform.ANDROID,
            current = true,
            createdAtUtc = "2026-07-18T06:00:00Z",
            lastActiveAtUtc = "2026-07-18T07:00:00Z",
        )
        SessionSecurityDashboard(listOf(session, session), emptyList())
    }
}

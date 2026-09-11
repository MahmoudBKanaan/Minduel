package com.minduel.app.architecture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionRecoveryPolicyTest {
    @Test fun `process access token is used when present`() {
        assertEquals("access-1", SessionRecoveryPolicy.tokenForRequest("access-1", hasRefreshCredential = true))
        assertTrue(SessionRecoveryPolicy.canRecover("access-1", hasRefreshCredential = false))
    }

    @Test fun `persisted refresh credential enables protected request after process recreation`() {
        assertEquals("refresh-required", SessionRecoveryPolicy.tokenForRequest(null, hasRefreshCredential = true))
        assertTrue(SessionRecoveryPolicy.canRecover(null, hasRefreshCredential = true))
    }

    @Test fun `missing session material cannot be recovered`() {
        assertNull(SessionRecoveryPolicy.tokenForRequest(null, hasRefreshCredential = false))
        assertFalse(SessionRecoveryPolicy.canRecover(null, hasRefreshCredential = false))
    }
}

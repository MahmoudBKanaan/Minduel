package com.minduel.core.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CriticalFlowStateTest {
    @Test fun `all non-content states block mutations`() {
        val states = listOf(
            CriticalFlowState.Loading, CriticalFlowState.Empty, CriticalFlowState.Offline,
            CriticalFlowState.PermissionDenied, CriticalFlowState.ValidationError(),
            CriticalFlowState.Cooldown(10), CriticalFlowState.Reconnecting,
            CriticalFlowState.Maintenance, CriticalFlowState.UnsupportedVersion,
            CriticalFlowState.DependencyUnavailable,
        )
        assertTrue(states.all(CriticalFlowPolicy::blocksMutation))
        assertFalse(CriticalFlowPolicy.blocksMutation(CriticalFlowState.Content))
    }

    @Test fun `cooldown retry obeys authoritative timestamp`() {
        val state = CriticalFlowState.Cooldown(1_000)
        assertFalse(CriticalFlowPolicy.mayRetry(state, 999))
        assertTrue(CriticalFlowPolicy.mayRetry(state, 1_000))
    }

    @Test fun `loading and reconnect retain accepted state`() {
        assertTrue(CriticalFlowPolicy.retainsAcceptedState(CriticalFlowState.Loading))
        assertTrue(CriticalFlowPolicy.retainsAcceptedState(CriticalFlowState.Reconnecting))
    }
}

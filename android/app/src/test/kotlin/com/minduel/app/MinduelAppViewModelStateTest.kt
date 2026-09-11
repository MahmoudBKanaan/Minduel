package com.minduel.app

import com.minduel.core.network.NetworkFailureKind
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MinduelAppViewModelStateTest {
    @Test fun `denied microphone permission is explicit`() {
        val next = MinduelAppStateReducer.microphonePermission(MinduelAppState(microphoneGranted = true), false)
        assertFalse(next.microphoneGranted)
        assertEquals(AppMessage.MICROPHONE_PERMISSION_DENIED, next.message)
    }

    @Test fun `offline failure retains existing accepted feature state`() {
        val original = MinduelAppState(activeBattleId = "safe-id", activeSequence = 17)
        val next = MinduelAppStateReducer.networkFailure(original, UnknownHostException())
        assertEquals(NetworkFailureKind.OFFLINE, next.failureKind)
        assertEquals(original.activeBattleId, next.activeBattleId)
        assertEquals(original.activeSequence, next.activeSequence)
    }
}

package com.minduel.app

import com.minduel.core.network.NetworkFailureMapper

/** Pure state transitions used by the application ViewModel and its unit tests. */
internal object MinduelAppStateReducer {
    fun microphonePermission(state: MinduelAppState, granted: Boolean): MinduelAppState =
        state.copy(
            microphoneGranted = granted,
            message = if (granted) null else AppMessage.MICROPHONE_PERMISSION_DENIED,
        )

    fun networkFailure(state: MinduelAppState, error: Throwable): MinduelAppState =
        state.copy(failureKind = NetworkFailureMapper.classify(error))
}

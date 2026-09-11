package com.minduel.core.model

/** Complete, mutually exclusive presentation state for participant-critical flows. */
public sealed interface CriticalFlowState {
    public data object Content : CriticalFlowState
    public data object Loading : CriticalFlowState
    public data object Empty : CriticalFlowState
    public data object Offline : CriticalFlowState
    public data object PermissionDenied : CriticalFlowState
    public data class ValidationError(val fieldKey: String? = null) : CriticalFlowState
    public data class Cooldown(val retryAtEpochMillis: Long) : CriticalFlowState
    public data object Reconnecting : CriticalFlowState
    public data object Maintenance : CriticalFlowState
    public data object UnsupportedVersion : CriticalFlowState
    public data object DependencyUnavailable : CriticalFlowState
}

public object CriticalFlowPolicy {
    public fun blocksMutation(state: CriticalFlowState): Boolean = state !is CriticalFlowState.Content

    public fun mayRetry(state: CriticalFlowState, nowEpochMillis: Long): Boolean =
        when (state) {
            CriticalFlowState.Offline,
            CriticalFlowState.DependencyUnavailable,
            CriticalFlowState.Reconnecting,
            -> true
            is CriticalFlowState.Cooldown -> nowEpochMillis >= state.retryAtEpochMillis
            else -> false
        }

    /** Loading/reconnect never erase previously accepted state; they only change presentation. */
    public fun retainsAcceptedState(state: CriticalFlowState): Boolean =
        state is CriticalFlowState.Loading || state is CriticalFlowState.Reconnecting
}

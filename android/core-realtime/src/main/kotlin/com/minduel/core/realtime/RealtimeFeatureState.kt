package com.minduel.core.realtime

import com.minduel.core.realtime.event.ImmutableBattleState
import com.minduel.core.realtime.event.MatchFoundEvent
import com.minduel.core.realtime.event.MatchFoundEventReducer
import com.minduel.core.realtime.event.MatchReleasedEvent
import com.minduel.core.realtime.event.MatchReleasedEventReducer
import com.minduel.core.realtime.event.MatchmakingState
import com.minduel.core.realtime.event.QueueJoinedEvent
import com.minduel.core.realtime.event.QueueJoinedEventReducer
import com.minduel.core.realtime.event.StateSnapshotEvent
import com.minduel.core.realtime.event.StateSnapshotEventReducer

/** Immutable participant projections. Values are copied from authoritative envelopes only. */
public data class RealtimeFeatureState(
    val matchmaking: MatchmakingState = MatchmakingState(),
    val battle: ImmutableBattleState = ImmutableBattleState(),
    val latest: RealtimeEnvelope? = null,
    val latestByType: Map<String, RealtimeEnvelope> = emptyMap(),
)

public object RealtimeFeatureReducer {
    public fun reduce(
        current: RealtimeFeatureState,
        envelope: RealtimeEnvelope,
    ): RealtimeFeatureState {
        val next =
            when (val event = envelope.event) {
                is QueueJoinedEvent ->
                    current.copy(
                        matchmaking =
                            current.matchmaking.copy(
                                queue = QueueJoinedEventReducer.reduce(current.matchmaking.queue, event),
                            ),
                    )
                is MatchFoundEvent -> current.copy(matchmaking = MatchFoundEventReducer.reduce(current.matchmaking, event))
                is MatchReleasedEvent -> current.copy(matchmaking = MatchReleasedEventReducer.reduce(current.matchmaking, event))
                is StateSnapshotEvent -> current.copy(battle = StateSnapshotEventReducer.reduce(current.battle, event))
                else -> current
            }
        return next.copy(
            latest = envelope,
            latestByType = next.latestByType + (envelope.type to envelope),
        )
    }
}

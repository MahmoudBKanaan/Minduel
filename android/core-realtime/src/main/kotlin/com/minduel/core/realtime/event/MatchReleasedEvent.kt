package com.minduel.core.realtime.event

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.OffsetDateTime
import java.util.UUID

public enum class MatchReleaseReason { DECLINED, EXPIRED, INVALIDATED }

public data class MatchReleasedEvent(
    public val schemaVersion: String,
    public val eventId: UUID,
    public val battleId: UUID,
    public val sequence: Long,
    public val serverTime: OffsetDateTime,
    public val correlationId: UUID,
    public val matchId: UUID,
    public val reason: MatchReleaseReason,
    public val cooldownUntil: OffsetDateTime?,
) {
    init {
        require(schemaVersion.matches(Regex("^[1-9][0-9]*\\.[0-9]+$")))
        require(sequence >= 0)
    }

    public companion object {
        public fun fromJsonString(value: String): MatchReleasedEvent {
            val envelope = Json.parseToJsonElement(value).jsonObject
            require(
                envelope.keys ==
                    setOf(
                        "schemaVersion",
                        "eventId",
                        "type",
                        "battleId",
                        "sequence",
                        "serverTime",
                        "correlationId",
                        "payload",
                    ),
            )
            require(envelope.getValue("type").jsonPrimitive.content == "MATCH_RELEASED")
            val payload = envelope.getValue("payload").jsonObject
            require(
                payload.keys == setOf("matchId", "reason") ||
                    payload.keys == setOf("matchId", "reason", "cooldownUntil"),
            )
            return MatchReleasedEvent(
                envelope.getValue("schemaVersion").jsonPrimitive.content,
                UUID.fromString(envelope.getValue("eventId").jsonPrimitive.content),
                UUID.fromString(envelope.getValue("battleId").jsonPrimitive.content),
                envelope
                    .getValue("sequence")
                    .jsonPrimitive.content
                    .toLong(),
                OffsetDateTime.parse(envelope.getValue("serverTime").jsonPrimitive.content),
                UUID.fromString(envelope.getValue("correlationId").jsonPrimitive.content),
                UUID.fromString(payload.getValue("matchId").jsonPrimitive.content),
                MatchReleaseReason.valueOf(payload.getValue("reason").jsonPrimitive.content),
                payload["cooldownUntil"]?.jsonPrimitive?.content?.let(OffsetDateTime::parse),
            )
        }
    }
}

public data class ImmutableMatchReleaseState(
    public val matchId: UUID? = null,
    public val reason: MatchReleaseReason? = null,
    public val cooldownUntil: OffsetDateTime? = null,
    public val lastSequence: Long = -1,
)

public object MatchReleasedEventReducer {
    public fun reduce(
        state: MatchmakingState,
        event: MatchReleasedEvent,
    ): MatchmakingState {
        require(event.sequence > state.match.lastSequence && event.sequence > state.release.lastSequence) {
            "Match release sequence must advance"
        }
        require(state.match.matchId == null || state.match.matchId == event.matchId) {
            "Released match must be the active reservation"
        }
        return state.copy(
            match = ImmutableMatchState(lastSequence = event.sequence),
            release =
                ImmutableMatchReleaseState(
                    event.matchId,
                    event.reason,
                    event.cooldownUntil,
                    event.sequence,
                ),
        )
    }
}

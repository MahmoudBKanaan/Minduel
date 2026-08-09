package com.minduel.core.realtime.event

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.OffsetDateTime
import java.util.UUID

public enum class OpponentReceivedState { REVEALED }

public data class ScoresRevealedEvent(
    public val schemaVersion: String,
    public val eventId: UUID,
    public val battleId: UUID,
    public val sequence: Long,
    public val serverTime: OffsetDateTime,
    public val correlationId: UUID,
    public val roundNumber: Int,
    public val receivedScoreId: UUID,
    public val receivedScore: Int,
    public val opponentReceivedState: OpponentReceivedState,
) {
    init {
        require(schemaVersion.matches(Regex("^[1-9][0-9]*\\.[0-9]+$")))
        require(sequence >= 0)
        require(roundNumber in 1..10)
        require(receivedScore in 0..10)
        require(opponentReceivedState == OpponentReceivedState.REVEALED)
    }

    public companion object {
        public fun fromJsonString(value: String): ScoresRevealedEvent {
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
            require(envelope.getValue("type").jsonPrimitive.content == "SCORES_REVEALED")
            val payload = envelope.getValue("payload").jsonObject
            require(
                payload.keys ==
                    setOf(
                        "roundNumber",
                        "receivedScoreId",
                        "receivedScore",
                        "opponentReceivedState",
                    ),
            )
            return ScoresRevealedEvent(
                envelope.getValue("schemaVersion").jsonPrimitive.content,
                UUID.fromString(envelope.getValue("eventId").jsonPrimitive.content),
                UUID.fromString(envelope.getValue("battleId").jsonPrimitive.content),
                envelope
                    .getValue("sequence")
                    .jsonPrimitive.content
                    .toLong(),
                OffsetDateTime.parse(envelope.getValue("serverTime").jsonPrimitive.content),
                UUID.fromString(envelope.getValue("correlationId").jsonPrimitive.content),
                payload
                    .getValue("roundNumber")
                    .jsonPrimitive.content
                    .toInt(),
                UUID.fromString(payload.getValue("receivedScoreId").jsonPrimitive.content),
                payload
                    .getValue("receivedScore")
                    .jsonPrimitive.content
                    .toInt(),
                OpponentReceivedState.valueOf(payload.getValue("opponentReceivedState").jsonPrimitive.content),
            )
        }
    }
}

public data class ImmutableScoreRevealState(
    public val battleId: UUID? = null,
    public val roundNumber: Int? = null,
    public val receivedScoreId: UUID? = null,
    public val receivedScore: Int? = null,
    public val opponentReceivedState: OpponentReceivedState? = null,
    public val revealed: Boolean = false,
    public val lastSequence: Long = -1,
)

public object ScoresRevealedEventReducer {
    public fun reduce(
        state: ImmutableScoreRevealState,
        event: ScoresRevealedEvent,
    ): ImmutableScoreRevealState {
        require(state.battleId == null || state.battleId == event.battleId) { "Score reveal battle mismatch" }
        require(event.sequence > state.lastSequence) { "Score reveal sequence must advance" }
        return ImmutableScoreRevealState(
            event.battleId,
            event.roundNumber,
            event.receivedScoreId,
            event.receivedScore,
            event.opponentReceivedState,
            true,
            event.sequence,
        )
    }
}

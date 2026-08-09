package com.minduel.core.realtime.event

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.OffsetDateTime
import java.util.UUID

public data class RoundCompletedEvent(
    public val schemaVersion: String,
    public val eventId: UUID,
    public val battleId: UUID,
    public val sequence: Long,
    public val serverTime: OffsetDateTime,
    public val correlationId: UUID,
    public val roundNumber: Int,
    public val completedAt: OffsetDateTime,
    public val nextRoundNumber: Int?,
) {
    init {
        require(schemaVersion.matches(Regex("^[1-9][0-9]*\\.[0-9]+$")))
        require(sequence >= 0)
        require(roundNumber in 1..10)
        require(nextRoundNumber == null || (roundNumber < 10 && nextRoundNumber == roundNumber + 1))
    }

    public companion object {
        public fun fromJsonString(value: String): RoundCompletedEvent {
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
            require(envelope.getValue("type").jsonPrimitive.content == "ROUND_COMPLETED")
            val payload = envelope.getValue("payload").jsonObject
            require(
                payload.keys == setOf("roundNumber", "completedAt") ||
                    payload.keys == setOf("roundNumber", "completedAt", "nextRoundNumber"),
            )
            return RoundCompletedEvent(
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
                OffsetDateTime.parse(payload.getValue("completedAt").jsonPrimitive.content),
                payload["nextRoundNumber"]?.jsonPrimitive?.content?.toInt(),
            )
        }
    }
}

public data class ImmutableRoundCompletionState(
    public val battleId: UUID? = null,
    public val completedRoundNumber: Int? = null,
    public val completedAt: OffsetDateTime? = null,
    public val nextRoundNumber: Int? = null,
    public val roundCompleted: Boolean = false,
    public val lastSequence: Long = -1,
)

public object RoundCompletedEventReducer {
    public fun reduce(
        state: ImmutableRoundCompletionState,
        event: RoundCompletedEvent,
    ): ImmutableRoundCompletionState {
        require(state.battleId == null || state.battleId == event.battleId) { "Round completion battle mismatch" }
        require(event.sequence > state.lastSequence) { "Round completion sequence must advance" }
        return ImmutableRoundCompletionState(
            event.battleId,
            event.roundNumber,
            event.completedAt,
            event.nextRoundNumber,
            true,
            event.sequence,
        )
    }
}

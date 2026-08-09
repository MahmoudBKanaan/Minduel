package com.minduel.core.realtime.event

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.OffsetDateTime
import java.util.UUID

public enum class AcceptedFairnessResponse { FAIR, UNFAIR }

public data class FairnessResponseAcceptedEvent(
    public val schemaVersion: String,
    public val eventId: UUID,
    public val battleId: UUID,
    public val sequence: Long,
    public val serverTime: OffsetDateTime,
    public val correlationId: UUID,
    public val roundNumber: Int,
    public val response: AcceptedFairnessResponse,
    public val acceptedAt: OffsetDateTime,
) {
    init {
        require(schemaVersion.matches(Regex("^[1-9][0-9]*\\.[0-9]+$")))
        require(sequence >= 0)
        require(roundNumber in 1..10)
    }

    public companion object {
        public fun fromJsonString(value: String): FairnessResponseAcceptedEvent {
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
            require(envelope.getValue("type").jsonPrimitive.content == "FAIRNESS_RESPONSE_ACCEPTED")
            val payload = envelope.getValue("payload").jsonObject
            require(payload.keys == setOf("roundNumber", "response", "acceptedAt"))
            return FairnessResponseAcceptedEvent(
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
                AcceptedFairnessResponse.valueOf(payload.getValue("response").jsonPrimitive.content),
                OffsetDateTime.parse(payload.getValue("acceptedAt").jsonPrimitive.content),
            )
        }
    }
}

public data class ImmutableFairnessResponseState(
    public val battleId: UUID? = null,
    public val roundNumber: Int? = null,
    public val response: AcceptedFairnessResponse? = null,
    public val acceptedAt: OffsetDateTime? = null,
    public val accepted: Boolean = false,
    public val lastSequence: Long = -1,
)

public object FairnessResponseAcceptedEventReducer {
    public fun reduce(
        state: ImmutableFairnessResponseState,
        event: FairnessResponseAcceptedEvent,
    ): ImmutableFairnessResponseState {
        require(state.battleId == null || state.battleId == event.battleId) { "Fairness battle mismatch" }
        require(event.sequence > state.lastSequence) { "Fairness acknowledgement sequence must advance" }
        require(!state.accepted || state.roundNumber != event.roundNumber) {
            "Only one final fairness response is accepted per round"
        }
        return ImmutableFairnessResponseState(
            event.battleId,
            event.roundNumber,
            event.response,
            event.acceptedAt,
            true,
            event.sequence,
        )
    }
}

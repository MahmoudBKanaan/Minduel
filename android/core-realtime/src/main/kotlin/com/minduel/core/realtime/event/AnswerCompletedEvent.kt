package com.minduel.core.realtime.event

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.OffsetDateTime
import java.util.UUID

public data class AnswerCompletedEvent(
    public val schemaVersion: String,
    public val eventId: UUID,
    public val battleId: UUID,
    public val sequence: Long,
    public val serverTime: OffsetDateTime,
    public val correlationId: UUID,
    public val roundNumber: Int,
    public val answerTurnId: UUID,
    public val speakerSeat: ParticipantSeat,
) {
    init {
        require(schemaVersion.matches(Regex("^[1-9][0-9]*\\.[0-9]+$")))
        require(sequence >= 0)
        require(roundNumber in 1..10)
    }

    public companion object {
        public fun fromJsonString(value: String): AnswerCompletedEvent {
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
            require(envelope.getValue("type").jsonPrimitive.content == "ANSWER_COMPLETED")
            val payload = envelope.getValue("payload").jsonObject
            require(payload.keys == setOf("roundNumber", "answerTurnId", "speakerSeat"))
            return AnswerCompletedEvent(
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
                UUID.fromString(payload.getValue("answerTurnId").jsonPrimitive.content),
                ParticipantSeat.valueOf(payload.getValue("speakerSeat").jsonPrimitive.content),
            )
        }
    }
}

public object AnswerCompletedEventReducer {
    public fun reduce(
        state: ImmutableAnswerTurnState,
        event: AnswerCompletedEvent,
    ): ImmutableAnswerTurnState {
        require(state.battleId == event.battleId) { "Answer completion battle mismatch" }
        require(state.answerTurnId == event.answerTurnId) { "Answer completion turn mismatch" }
        require(state.roundNumber == event.roundNumber && state.speakerSeat == event.speakerSeat) {
            "Answer completion state mismatch"
        }
        require(event.sequence > state.lastSequence) { "Answer completion sequence must advance" }
        return state.copy(active = false, deadline = null, warningAt = null, lastSequence = event.sequence)
    }
}

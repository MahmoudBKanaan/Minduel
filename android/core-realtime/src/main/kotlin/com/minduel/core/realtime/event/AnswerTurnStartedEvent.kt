package com.minduel.core.realtime.event

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.OffsetDateTime
import java.util.UUID

public data class AnswerTurnStartedEvent(
    public val schemaVersion: String,
    public val eventId: UUID,
    public val battleId: UUID,
    public val sequence: Long,
    public val serverTime: OffsetDateTime,
    public val correlationId: UUID,
    public val roundNumber: Int,
    public val answerTurnId: UUID,
    public val speakerSeat: ParticipantSeat,
    public val deadline: OffsetDateTime,
    public val warningAt: OffsetDateTime,
) {
    init {
        require(schemaVersion.matches(Regex("^[1-9][0-9]*\\.[0-9]+$")))
        require(sequence >= 0)
        require(roundNumber in 1..10)
        require(!warningAt.isAfter(deadline))
    }

    public companion object {
        public fun fromJsonString(value: String): AnswerTurnStartedEvent {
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
            require(envelope.getValue("type").jsonPrimitive.content == "ANSWER_TURN_STARTED")
            val payload = envelope.getValue("payload").jsonObject
            require(payload.keys == setOf("roundNumber", "answerTurnId", "speakerSeat", "deadline", "warningAt"))
            return AnswerTurnStartedEvent(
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
                OffsetDateTime.parse(payload.getValue("deadline").jsonPrimitive.content),
                OffsetDateTime.parse(payload.getValue("warningAt").jsonPrimitive.content),
            )
        }
    }
}

public data class ImmutableAnswerTurnState(
    public val battleId: UUID? = null,
    public val roundNumber: Int? = null,
    public val answerTurnId: UUID? = null,
    public val speakerSeat: ParticipantSeat? = null,
    public val deadline: OffsetDateTime? = null,
    public val warningAt: OffsetDateTime? = null,
    public val active: Boolean = false,
    public val lastSequence: Long = -1,
)

public object AnswerTurnStartedEventReducer {
    public fun reduce(
        state: ImmutableAnswerTurnState,
        event: AnswerTurnStartedEvent,
    ): ImmutableAnswerTurnState {
        require(state.battleId == null || state.battleId == event.battleId) { "Answer turn battle mismatch" }
        require(event.sequence > state.lastSequence) { "Answer turn sequence must advance" }
        return ImmutableAnswerTurnState(
            event.battleId,
            event.roundNumber,
            event.answerTurnId,
            event.speakerSeat,
            event.deadline,
            event.warningAt,
            true,
            event.sequence,
        )
    }
}

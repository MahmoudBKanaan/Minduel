package com.minduel.core.realtime.event

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.OffsetDateTime
import java.util.UUID

public enum class ParticipantSeat { A, B }

public data class RoundStartedEvent(
    public val schemaVersion: String,
    public val eventId: UUID,
    public val battleId: UUID,
    public val sequence: Long,
    public val serverTime: OffsetDateTime,
    public val correlationId: UUID,
    public val roundNumber: Int,
    public val questionVersionId: UUID,
    public val wording: String,
    public val scoringGuidance: String,
    public val firstSpeakerSeat: ParticipantSeat,
    public val deadline: OffsetDateTime,
) {
    init {
        require(schemaVersion.matches(Regex("^[1-9][0-9]*\\.[0-9]+$")))
        require(sequence >= 0)
        require(roundNumber in 1..10)
        require(wording.isNotBlank() && wording.length <= 2000)
        require(scoringGuidance.isNotBlank() && scoringGuidance.length <= 1000)
        require(firstSpeakerSeat == if (roundNumber % 2 == 1) ParticipantSeat.A else ParticipantSeat.B)
    }

    public companion object {
        public fun fromJsonString(value: String): RoundStartedEvent {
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
            require(envelope.getValue("type").jsonPrimitive.content == "ROUND_STARTED")
            val payload = envelope.getValue("payload").jsonObject
            require(
                payload.keys ==
                    setOf(
                        "roundNumber",
                        "questionVersionId",
                        "wording",
                        "scoringGuidance",
                        "firstSpeakerSeat",
                        "deadline",
                    ),
            )
            return RoundStartedEvent(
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
                UUID.fromString(payload.getValue("questionVersionId").jsonPrimitive.content),
                payload.getValue("wording").jsonPrimitive.content,
                payload.getValue("scoringGuidance").jsonPrimitive.content,
                ParticipantSeat.valueOf(payload.getValue("firstSpeakerSeat").jsonPrimitive.content),
                OffsetDateTime.parse(payload.getValue("deadline").jsonPrimitive.content),
            )
        }
    }
}

public data class ImmutableRoundState(
    public val battleId: UUID? = null,
    public val roundNumber: Int? = null,
    public val questionVersionId: UUID? = null,
    public val wording: String? = null,
    public val scoringGuidance: String? = null,
    public val firstSpeakerSeat: ParticipantSeat? = null,
    public val deadline: OffsetDateTime? = null,
    public val lastSequence: Long = -1,
)

public object RoundStartedEventReducer {
    public fun reduce(
        state: ImmutableRoundState,
        event: RoundStartedEvent,
    ): ImmutableRoundState {
        require(state.battleId == null || state.battleId == event.battleId) { "Round battle mismatch" }
        require(event.sequence > state.lastSequence) { "Round event sequence must advance" }
        require(state.roundNumber == null || event.roundNumber > state.roundNumber) { "Round must advance" }
        return ImmutableRoundState(
            event.battleId,
            event.roundNumber,
            event.questionVersionId,
            event.wording,
            event.scoringGuidance,
            event.firstSpeakerSeat,
            event.deadline,
            event.sequence,
        )
    }
}

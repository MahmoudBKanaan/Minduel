package com.minduel.core.realtime.event

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.OffsetDateTime
import java.util.UUID

public data class PeerScoreAcceptedEvent(
    public val schemaVersion: String,
    public val eventId: UUID,
    public val battleId: UUID,
    public val sequence: Long,
    public val serverTime: OffsetDateTime,
    public val correlationId: UUID,
    public val roundNumber: Int,
    public val submittedScoreId: UUID,
    public val acceptedAt: OffsetDateTime,
    public val ownSubmittedScore: Int?,
) {
    init {
        require(schemaVersion.matches(Regex("^[1-9][0-9]*\\.[0-9]+$")))
        require(sequence >= 0)
        require(roundNumber in 1..10)
        require(ownSubmittedScore == null || ownSubmittedScore in 0..10)
    }

    public companion object {
        public fun fromJsonString(value: String): PeerScoreAcceptedEvent {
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
            require(envelope.getValue("type").jsonPrimitive.content == "PEER_SCORE_ACCEPTED")
            val payload = envelope.getValue("payload").jsonObject
            require(
                payload.keys == setOf("roundNumber", "submittedScoreId", "acceptedAt") ||
                    payload.keys == setOf("roundNumber", "submittedScoreId", "acceptedAt", "ownSubmittedScore"),
            )
            return PeerScoreAcceptedEvent(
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
                UUID.fromString(payload.getValue("submittedScoreId").jsonPrimitive.content),
                OffsetDateTime.parse(payload.getValue("acceptedAt").jsonPrimitive.content),
                payload["ownSubmittedScore"]?.jsonPrimitive?.content?.toInt(),
            )
        }
    }
}

public data class ImmutablePeerScoreSubmissionState(
    public val battleId: UUID? = null,
    public val roundNumber: Int? = null,
    public val submittedScoreId: UUID? = null,
    public val acceptedAt: OffsetDateTime? = null,
    public val ownSubmittedScore: Int? = null,
    public val accepted: Boolean = false,
    public val lastSequence: Long = -1,
)

public object PeerScoreAcceptedEventReducer {
    public fun reduce(
        state: ImmutablePeerScoreSubmissionState,
        event: PeerScoreAcceptedEvent,
    ): ImmutablePeerScoreSubmissionState {
        require(state.battleId == null || state.battleId == event.battleId) { "Score battle mismatch" }
        require(event.sequence > state.lastSequence) { "Score acknowledgement sequence must advance" }
        return ImmutablePeerScoreSubmissionState(
            event.battleId,
            event.roundNumber,
            event.submittedScoreId,
            event.acceptedAt,
            event.ownSubmittedScore,
            true,
            event.sequence,
        )
    }
}

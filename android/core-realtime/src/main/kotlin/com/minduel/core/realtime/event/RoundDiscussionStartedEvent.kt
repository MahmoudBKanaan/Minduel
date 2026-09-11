package com.minduel.core.realtime.event

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.OffsetDateTime
import java.util.UUID

public data class RoundDiscussionStartedEvent(
    public val schemaVersion: String,
    public val eventId: UUID,
    public val battleId: UUID,
    public val sequence: Long,
    public val serverTime: OffsetDateTime,
    public val correlationId: UUID,
    public val roundNumber: Int,
    public val startedAt: OffsetDateTime,
    public val softDeadline: OffsetDateTime,
    public val maximumDeadline: OffsetDateTime,
) {
    init {
        require(schemaVersion.matches(Regex("^[1-9][0-9]*\\.[0-9]+$")))
        require(sequence >= 0)
        require(roundNumber in 1..10)
        require(!softDeadline.isBefore(startedAt))
        require(!maximumDeadline.isBefore(softDeadline))
    }

    public companion object {
        public fun fromJsonString(value: String): RoundDiscussionStartedEvent {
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
            require(envelope.getValue("type").jsonPrimitive.content == "ROUND_DISCUSSION_STARTED")
            val payload = envelope.getValue("payload").jsonObject
            require(payload.keys == setOf("roundNumber", "startedAt", "softDeadline", "maximumDeadline"))
            return RoundDiscussionStartedEvent(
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
                OffsetDateTime.parse(payload.getValue("startedAt").jsonPrimitive.content),
                OffsetDateTime.parse(payload.getValue("softDeadline").jsonPrimitive.content),
                OffsetDateTime.parse(payload.getValue("maximumDeadline").jsonPrimitive.content),
            )
        }
    }
}

public data class ImmutableRoundDiscussionState(
    public val battleId: UUID? = null,
    public val roundNumber: Int? = null,
    public val startedAt: OffsetDateTime? = null,
    public val softDeadline: OffsetDateTime? = null,
    public val maximumDeadline: OffsetDateTime? = null,
    public val active: Boolean = false,
    public val lastSequence: Long = -1,
)

public object RoundDiscussionStartedEventReducer {
    public fun reduce(
        state: ImmutableRoundDiscussionState,
        event: RoundDiscussionStartedEvent,
    ): ImmutableRoundDiscussionState {
        require(state.battleId == null || state.battleId == event.battleId) { "Discussion battle mismatch" }
        require(event.sequence > state.lastSequence) { "Discussion sequence must advance" }
        return ImmutableRoundDiscussionState(
            event.battleId,
            event.roundNumber,
            event.startedAt,
            event.softDeadline,
            event.maximumDeadline,
            true,
            event.sequence,
        )
    }
}

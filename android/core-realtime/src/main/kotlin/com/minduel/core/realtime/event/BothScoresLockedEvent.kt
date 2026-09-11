package com.minduel.core.realtime.event

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.OffsetDateTime
import java.util.UUID

public data class BothScoresLockedEvent(
    public val schemaVersion: String,
    public val eventId: UUID,
    public val battleId: UUID,
    public val sequence: Long,
    public val serverTime: OffsetDateTime,
    public val correlationId: UUID,
    public val roundNumber: Int,
    public val lockedAt: OffsetDateTime,
) {
    init {
        require(schemaVersion.matches(Regex("^[1-9][0-9]*\\.[0-9]+$")))
        require(sequence >= 0)
        require(roundNumber in 1..10)
    }

    public companion object {
        public fun fromJsonString(value: String): BothScoresLockedEvent {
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
            require(envelope.getValue("type").jsonPrimitive.content == "BOTH_SCORES_LOCKED")
            val payload = envelope.getValue("payload").jsonObject
            require(payload.keys == setOf("roundNumber", "lockedAt"))
            return BothScoresLockedEvent(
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
                OffsetDateTime.parse(payload.getValue("lockedAt").jsonPrimitive.content),
            )
        }
    }
}

public data class ImmutableScoreLockState(
    public val battleId: UUID? = null,
    public val roundNumber: Int? = null,
    public val lockedAt: OffsetDateTime? = null,
    public val bothScoresLocked: Boolean = false,
    public val lastSequence: Long = -1,
)

public object BothScoresLockedEventReducer {
    public fun reduce(
        state: ImmutableScoreLockState,
        event: BothScoresLockedEvent,
    ): ImmutableScoreLockState {
        require(state.battleId == null || state.battleId == event.battleId) { "Score-lock battle mismatch" }
        require(event.sequence > state.lastSequence) { "Score-lock sequence must advance" }
        return ImmutableScoreLockState(
            event.battleId,
            event.roundNumber,
            event.lockedAt,
            true,
            event.sequence,
        )
    }
}

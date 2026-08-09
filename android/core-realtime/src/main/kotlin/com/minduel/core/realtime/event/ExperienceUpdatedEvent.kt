package com.minduel.core.realtime.event

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID

public data class ExperienceUpdatedEvent(
    public val battleId: UUID,
    public val sequence: Long,
    public val previousTotal: Long,
    public val gain: Long,
    public val newTotal: Long,
    public val titleKey: String,
    public val progressionVersion: String,
) {
    init {
        require(sequence >= 0 && previousTotal >= 0 && gain >= 0)
        require(newTotal == Math.addExact(previousTotal, gain))
        require(titleKey.matches(Regex("^[a-z][a-z0-9]*(?:[._-][a-z0-9]+)*$")) && titleKey.length <= 100)
        require(progressionVersion.matches(Regex("^[1-9][0-9]*\\.[0-9]+(?:\\.[0-9]+)?$")))
    }

    public companion object {
        public fun fromJsonString(value: String): ExperienceUpdatedEvent {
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
            require(envelope.getValue("type").jsonPrimitive.content == "EXPERIENCE_UPDATED")
            val payload = envelope.getValue("payload").jsonObject
            require(payload.keys == setOf("previousTotal", "gain", "newTotal", "titleKey", "progressionVersion"))
            return ExperienceUpdatedEvent(
                UUID.fromString(envelope.getValue("battleId").jsonPrimitive.content),
                envelope
                    .getValue("sequence")
                    .jsonPrimitive.content
                    .toLong(),
                payload
                    .getValue("previousTotal")
                    .jsonPrimitive.content
                    .toLong(),
                payload
                    .getValue("gain")
                    .jsonPrimitive.content
                    .toLong(),
                payload
                    .getValue("newTotal")
                    .jsonPrimitive.content
                    .toLong(),
                payload.getValue("titleKey").jsonPrimitive.content,
                payload.getValue("progressionVersion").jsonPrimitive.content,
            )
        }
    }
}

public data class ImmutableProgressionState(
    public val battleId: UUID? = null,
    public val lastSequence: Long = -1,
    public val experienceTotal: Long = 0,
    public val lastGain: Long = 0,
    public val titleKey: String? = null,
    public val progressionVersion: String? = null,
)

public object ExperienceUpdatedEventReducer {
    public fun reduce(
        state: ImmutableProgressionState,
        event: ExperienceUpdatedEvent,
    ): ImmutableProgressionState {
        require(state.battleId == null || state.battleId == event.battleId)
        require(event.sequence > state.lastSequence) { "Experience update sequence must advance" }
        if (state.lastSequence >= 0) {
            require(state.experienceTotal == event.previousTotal) {
                "Experience update must continue from authoritative total"
            }
        }
        return ImmutableProgressionState(
            event.battleId,
            event.sequence,
            event.newTotal,
            event.gain,
            event.titleKey,
            event.progressionVersion,
        )
    }
}

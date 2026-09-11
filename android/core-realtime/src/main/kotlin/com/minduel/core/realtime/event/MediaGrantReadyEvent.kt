package com.minduel.core.realtime.event

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.OffsetDateTime
import java.util.UUID

public data class MediaGrantReadyEvent(
    public val schemaVersion: String,
    public val eventId: UUID,
    public val battleId: UUID,
    public val sequence: Long,
    public val serverTime: OffsetDateTime,
    public val correlationId: UUID,
    public val grantAvailable: Boolean,
    public val expiresAt: OffsetDateTime,
) {
    init {
        require(schemaVersion.matches(Regex("^[1-9][0-9]*\\.[0-9]+$")))
        require(sequence >= 0)
    }

    public companion object {
        public fun fromJsonString(value: String): MediaGrantReadyEvent {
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
            require(envelope.getValue("type").jsonPrimitive.content == "MEDIA_GRANT_READY")
            val payload = envelope.getValue("payload").jsonObject
            require(payload.keys == setOf("battleId", "grantAvailable", "expiresAt"))
            val battleId = UUID.fromString(envelope.getValue("battleId").jsonPrimitive.content)
            require(battleId == UUID.fromString(payload.getValue("battleId").jsonPrimitive.content))
            return MediaGrantReadyEvent(
                envelope.getValue("schemaVersion").jsonPrimitive.content,
                UUID.fromString(envelope.getValue("eventId").jsonPrimitive.content),
                battleId,
                envelope
                    .getValue("sequence")
                    .jsonPrimitive.content
                    .toLong(),
                OffsetDateTime.parse(envelope.getValue("serverTime").jsonPrimitive.content),
                UUID.fromString(envelope.getValue("correlationId").jsonPrimitive.content),
                payload
                    .getValue("grantAvailable")
                    .jsonPrimitive.content
                    .toBooleanStrict(),
                OffsetDateTime.parse(payload.getValue("expiresAt").jsonPrimitive.content),
            )
        }
    }
}

public data class ImmutableBattleMediaState(
    public val battleId: UUID? = null,
    public val grantAvailable: Boolean = false,
    public val expiresAt: OffsetDateTime? = null,
    public val lastSequence: Long = -1,
)

public object MediaGrantReadyEventReducer {
    public fun reduce(
        state: ImmutableBattleMediaState,
        event: MediaGrantReadyEvent,
    ): ImmutableBattleMediaState {
        require(state.battleId == null || state.battleId == event.battleId) { "Media event battle mismatch" }
        require(event.sequence > state.lastSequence) { "Media event sequence must advance" }
        return ImmutableBattleMediaState(
            event.battleId,
            event.grantAvailable,
            event.expiresAt,
            event.sequence,
        )
    }
}

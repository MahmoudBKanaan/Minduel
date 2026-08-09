package com.minduel.core.realtime.event

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.OffsetDateTime
import java.util.UUID

public data class BattleTerminatedEvent(
    public val battleId: UUID,
    public val sequence: Long,
    public val reason: String,
    public val terminatedAt: OffsetDateTime,
    public val resultStatus: String,
    public val reportAllowed: Boolean,
    public val experienceAwarded: Boolean,
) {
    init {
        require(sequence >= 0)
        require(reason in setOf("COMPLETED", "USER_EXIT", "SAFETY", "TECHNICAL", "DISCONNECT", "MODERATION", "SYSTEM"))
        require(resultStatus in setOf("NOT_AVAILABLE", "PENDING", "READY"))
        require(!experienceAwarded || (reason == "COMPLETED" && resultStatus == "READY")) {
            "Experience requires an ordinary completed result that is ready"
        }
    }

    public companion object {
        public fun fromJsonString(value: String): BattleTerminatedEvent {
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
            require(envelope.getValue("type").jsonPrimitive.content == "BATTLE_TERMINATED")
            val payload = envelope.getValue("payload").jsonObject
            require(payload.keys == setOf("reason", "terminatedAt", "resultStatus", "reportAllowed", "experienceAwarded"))
            return BattleTerminatedEvent(
                UUID.fromString(envelope.getValue("battleId").jsonPrimitive.content),
                envelope
                    .getValue("sequence")
                    .jsonPrimitive.content
                    .toLong(),
                payload.getValue("reason").jsonPrimitive.content,
                OffsetDateTime.parse(payload.getValue("terminatedAt").jsonPrimitive.content),
                payload.getValue("resultStatus").jsonPrimitive.content,
                payload
                    .getValue("reportAllowed")
                    .jsonPrimitive.content
                    .toBooleanStrict(),
                payload
                    .getValue("experienceAwarded")
                    .jsonPrimitive.content
                    .toBooleanStrict(),
            )
        }
    }
}

public data class ImmutableBattleTerminationState(
    public val battleId: UUID? = null,
    public val lastSequence: Long = -1,
    public val terminated: Boolean = false,
    public val reason: String? = null,
    public val terminatedAt: OffsetDateTime? = null,
    public val resultStatus: String? = null,
    public val reportAllowed: Boolean = false,
    public val experienceAwarded: Boolean = false,
)

public object BattleTerminatedEventReducer {
    public fun reduce(
        state: ImmutableBattleTerminationState,
        event: BattleTerminatedEvent,
    ): ImmutableBattleTerminationState {
        require(state.battleId == null || state.battleId == event.battleId)
        require(event.sequence > state.lastSequence) { "Battle termination sequence must advance" }
        return ImmutableBattleTerminationState(
            event.battleId,
            event.sequence,
            true,
            event.reason,
            event.terminatedAt,
            event.resultStatus,
            event.reportAllowed,
            event.experienceAwarded,
        )
    }
}

package com.minduel.core.realtime.event

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.OffsetDateTime
import java.util.UUID

public data class SafeOpponent(
    public val participantId: UUID,
    public val alias: String,
    public val avatarId: String,
) {
    init {
        require(alias.isNotBlank() && alias.length <= 40)
        require(avatarId.isNotBlank() && avatarId.length <= 100)
    }
}

public data class MatchFoundEvent(
    public val schemaVersion: String,
    public val eventId: UUID,
    public val battleId: UUID,
    public val sequence: Long,
    public val serverTime: OffsetDateTime,
    public val correlationId: UUID,
    public val matchId: UUID,
    public val safeOpponent: SafeOpponent,
    public val leaseExpiresAt: OffsetDateTime,
    public val mode: QueueMode,
    public val competitionVersionId: UUID?,
) {
    init {
        require(schemaVersion.matches(Regex("^[1-9][0-9]*\\.[0-9]+$")))
        require(sequence >= 0)
        require(mode != QueueMode.COMPETITION || competitionVersionId != null)
    }

    public companion object {
        public fun fromJsonString(value: String): MatchFoundEvent {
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
            require(envelope.getValue("type").jsonPrimitive.content == "MATCH_FOUND")
            val payload = envelope.getValue("payload").jsonObject
            require(
                payload.keys == setOf("matchId", "safeOpponent", "leaseExpiresAt", "mode") ||
                    payload.keys == setOf("matchId", "safeOpponent", "leaseExpiresAt", "mode", "competitionVersionId"),
            )
            val opponent = payload.getValue("safeOpponent").jsonObject
            require(opponent.keys == setOf("participantId", "alias", "avatarId"))
            return MatchFoundEvent(
                envelope.getValue("schemaVersion").jsonPrimitive.content,
                UUID.fromString(envelope.getValue("eventId").jsonPrimitive.content),
                UUID.fromString(envelope.getValue("battleId").jsonPrimitive.content),
                envelope
                    .getValue("sequence")
                    .jsonPrimitive.content
                    .toLong(),
                OffsetDateTime.parse(envelope.getValue("serverTime").jsonPrimitive.content),
                UUID.fromString(envelope.getValue("correlationId").jsonPrimitive.content),
                UUID.fromString(payload.getValue("matchId").jsonPrimitive.content),
                SafeOpponent(
                    UUID.fromString(opponent.getValue("participantId").jsonPrimitive.content),
                    opponent.getValue("alias").jsonPrimitive.content,
                    opponent.getValue("avatarId").jsonPrimitive.content,
                ),
                OffsetDateTime.parse(payload.getValue("leaseExpiresAt").jsonPrimitive.content),
                QueueMode.valueOf(payload.getValue("mode").jsonPrimitive.content),
                payload["competitionVersionId"]?.jsonPrimitive?.content?.let(UUID::fromString),
            )
        }
    }
}

public data class ImmutableMatchState(
    public val matchId: UUID? = null,
    public val safeOpponent: SafeOpponent? = null,
    public val leaseExpiresAt: OffsetDateTime? = null,
    public val mode: QueueMode? = null,
    public val competitionVersionId: UUID? = null,
    public val lastSequence: Long = -1,
)

public data class MatchmakingState(
    public val queue: ImmutableQueueState = ImmutableQueueState(),
    public val match: ImmutableMatchState = ImmutableMatchState(),
    public val release: ImmutableMatchReleaseState = ImmutableMatchReleaseState(),
)

public object MatchFoundEventReducer {
    public fun reduce(
        state: MatchmakingState,
        event: MatchFoundEvent,
    ): MatchmakingState {
        require(event.sequence > state.match.lastSequence) { "Match event sequence must advance" }
        return state.copy(
            queue = ImmutableQueueState(lastSequence = event.sequence),
            match =
                ImmutableMatchState(
                    event.matchId,
                    event.safeOpponent,
                    event.leaseExpiresAt,
                    event.mode,
                    event.competitionVersionId,
                    event.sequence,
                ),
        )
    }
}

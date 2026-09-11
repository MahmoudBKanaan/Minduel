package com.minduel.core.realtime.event

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.OffsetDateTime
import java.util.UUID

public data class StateSnapshotEvent(
    public val battleId: UUID,
    public val sequence: Long,
    public val state: String,
    public val roundNumber: Int?,
    public val roundPhase: String?,
    public val currentDeadline: OffsetDateTime?,
    public val participantId: UUID,
    public val participantSubmittedCurrentAction: Boolean,
    public val opponentAlias: String,
    public val revealState: String,
    public val ownSubmittedScore: Int?,
    public val receivedScoreId: UUID?,
    public val receivedScore: Int?,
) {
    init {
        require(sequence >= 0)
        require(roundNumber == null || roundNumber in 1..10)
        require(ownSubmittedScore == null || ownSubmittedScore in 0..10)
        require(receivedScore == null || receivedScore in 0..10)
        require(revealState == "REVEALED" || receivedScore == null)
    }

    public companion object {
        @Suppress("LongMethod") // Closed-object parsing stays contiguous so concealed fields are auditable.
        public fun fromJsonString(value: String): StateSnapshotEvent {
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
            require(envelope.getValue("type").jsonPrimitive.content == "STATE_SNAPSHOT")
            val payload = envelope.closed("payload", setOf("battle", "currentSequence", "state", "round", "deadlines", "participantScores"))
            val battle = payload.closed("battle", setOf("battleId", "participant", "opponent"))
            val participant = battle.closed("participant", setOf("participantId", "ready", "connected", "submittedCurrentAction"))
            val opponent = battle.closed("opponent", setOf("participantId", "alias", "avatarId", "ready", "connected"))
            val deadlines = payload.closed("deadlines", setOf("currentDeadline", "warningAt", "softDeadline", "maximumDeadline"))
            val scores = payload.closed("participantScores", setOf("revealState", "ownSubmittedScore", "receivedScoreId", "receivedScore"))
            val round = payload["round"]?.takeUnless { it is JsonNull }?.jsonObject
            if (round != null) require(round.keys == setOf("roundNumber", "phase"))
            val battleId = UUID.fromString(envelope.getValue("battleId").jsonPrimitive.content)
            require(battleId == UUID.fromString(battle.getValue("battleId").jsonPrimitive.content))
            val sequence =
                envelope
                    .getValue("sequence")
                    .jsonPrimitive.content
                    .toLong()
            require(
                sequence ==
                    payload
                        .getValue("currentSequence")
                        .jsonPrimitive.content
                        .toLong(),
            )
            return StateSnapshotEvent(
                battleId,
                sequence,
                payload.getValue("state").jsonPrimitive.content,
                round
                    ?.getValue("roundNumber")
                    ?.jsonPrimitive
                    ?.content
                    ?.toInt(),
                round?.getValue("phase")?.jsonPrimitive?.content,
                deadlines.nullableText("currentDeadline")?.let(OffsetDateTime::parse),
                UUID.fromString(participant.getValue("participantId").jsonPrimitive.content),
                participant
                    .getValue("submittedCurrentAction")
                    .jsonPrimitive.content
                    .toBooleanStrict(),
                opponent.getValue("alias").jsonPrimitive.content,
                scores.getValue("revealState").jsonPrimitive.content,
                scores.nullableText("ownSubmittedScore")?.toInt(),
                scores.nullableText("receivedScoreId")?.let(UUID::fromString),
                scores.nullableText("receivedScore")?.toInt(),
            )
        }

        private fun JsonObject.closed(
            name: String,
            fields: Set<String>,
        ): JsonObject {
            val result = getValue(name).jsonObject
            require(result.keys == fields) { "Unexpected $name fields" }
            return result
        }

        private fun JsonObject.nullableText(name: String): String? = getValue(name).takeUnless { it is JsonNull }?.jsonPrimitive?.content
    }
}

public data class ImmutableBattleState(
    public val battleId: UUID? = null,
    public val sequence: Long = -1,
    public val state: String? = null,
    public val roundNumber: Int? = null,
    public val roundPhase: String? = null,
    public val deadline: OffsetDateTime? = null,
    public val participantId: UUID? = null,
    public val participantSubmittedCurrentAction: Boolean = false,
    public val opponentAlias: String? = null,
    public val revealState: String? = null,
    public val ownSubmittedScore: Int? = null,
    public val receivedScoreId: UUID? = null,
    public val receivedScore: Int? = null,
)

public object StateSnapshotEventReducer {
    public fun reduce(
        state: ImmutableBattleState,
        event: StateSnapshotEvent,
    ): ImmutableBattleState {
        require(state.battleId == null || state.battleId == event.battleId)
        require(event.sequence >= state.sequence) { "Snapshot sequence cannot move backwards" }
        return ImmutableBattleState(
            event.battleId,
            event.sequence,
            event.state,
            event.roundNumber,
            event.roundPhase,
            event.currentDeadline,
            event.participantId,
            event.participantSubmittedCurrentAction,
            event.opponentAlias,
            event.revealState,
            event.ownSubmittedScore,
            event.receivedScoreId,
            event.receivedScore,
        )
    }
}

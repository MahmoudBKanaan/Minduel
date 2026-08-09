package com.minduel.core.realtime.event

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID

public data class BattleResultReadyEvent(
    public val battleId: UUID,
    public val sequence: Long,
    public val outcome: String,
    public val participantAlias: String,
    public val opponentAlias: String,
    public val participantRawScore: Double,
    public val opponentRawScore: Double,
    public val participantStrikeTotal: Int,
    public val opponentStrikeTotal: Int,
    public val participantPenalty: Int,
    public val opponentPenalty: Int,
    public val participantAdjustedScore: Double,
    public val opponentAdjustedScore: Double,
    public val experienceAward: Int,
    public val title: String,
) {
    init {
        require(sequence >= 0)
        require(outcome in setOf("WIN", "LOSS", "DRAW", "CANCELLED"))
        require(participantAlias.length in 3..30 && opponentAlias.length in 3..30)
        require(listOf(participantRawScore, opponentRawScore, participantAdjustedScore, opponentAdjustedScore).all { it >= 0 })
        require(participantStrikeTotal >= 0 && opponentStrikeTotal >= 0)
        require(participantPenalty >= 0 && opponentPenalty >= 0 && experienceAward >= 0)
        require(title.isNotBlank() && title.length <= 100)
    }

    public companion object {
        public fun fromJsonString(value: String): BattleResultReadyEvent {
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
            require(envelope.getValue("type").jsonPrimitive.content == "BATTLE_RESULT_READY")
            val payload =
                envelope.closed(
                    "payload",
                    setOf("outcome", "aliases", "rawScores", "strikeTotals", "penalties", "adjustedScores", "experienceAward", "title"),
                )
            val aliases = payload.closed("aliases")
            val raw = payload.closed("rawScores")
            val strikes = payload.closed("strikeTotals")
            val penalties = payload.closed("penalties")
            val adjusted = payload.closed("adjustedScores")
            return BattleResultReadyEvent(
                UUID.fromString(envelope.getValue("battleId").jsonPrimitive.content),
                envelope
                    .getValue("sequence")
                    .jsonPrimitive.content
                    .toLong(),
                payload.getValue("outcome").jsonPrimitive.content,
                aliases.text("participant"),
                aliases.text("opponent"),
                raw.number("participant"),
                raw.number("opponent"),
                strikes.integer("participant"),
                strikes.integer("opponent"),
                penalties.integer("participant"),
                penalties.integer("opponent"),
                adjusted.number("participant"),
                adjusted.number("opponent"),
                payload
                    .getValue("experienceAward")
                    .jsonPrimitive.content
                    .toInt(),
                payload.getValue("title").jsonPrimitive.content,
            )
        }

        private fun JsonObject.closed(
            name: String,
            fields: Set<String> = setOf("participant", "opponent"),
        ): JsonObject {
            val result = getValue(name).jsonObject
            require(result.keys == fields) { "Unexpected $name fields" }
            return result
        }

        private fun JsonObject.text(name: String): String = getValue(name).jsonPrimitive.content

        private fun JsonObject.number(name: String): Double = text(name).toDouble()

        private fun JsonObject.integer(name: String): Int = text(name).toInt()
    }
}

public data class ImmutableBattleResultState(
    public val battleId: UUID? = null,
    public val lastSequence: Long = -1,
    public val resultReady: Boolean = false,
    public val outcome: String? = null,
    public val participantAdjustedScore: Double? = null,
    public val opponentAdjustedScore: Double? = null,
    public val participantStrikeTotal: Int? = null,
    public val opponentStrikeTotal: Int? = null,
    public val experienceAward: Int = 0,
    public val title: String? = null,
)

public object BattleResultReadyEventReducer {
    public fun reduce(
        state: ImmutableBattleResultState,
        event: BattleResultReadyEvent,
    ): ImmutableBattleResultState {
        require(state.battleId == null || state.battleId == event.battleId)
        require(event.sequence > state.lastSequence) { "Battle result sequence must advance" }
        return ImmutableBattleResultState(
            event.battleId,
            event.sequence,
            true,
            event.outcome,
            event.participantAdjustedScore,
            event.opponentAdjustedScore,
            event.participantStrikeTotal,
            event.opponentStrikeTotal,
            event.experienceAward,
            event.title,
        )
    }
}

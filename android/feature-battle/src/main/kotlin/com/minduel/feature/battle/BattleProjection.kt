package com.minduel.feature.battle

enum class BattlePhase {
    CONNECTING,
    ACTIVE,
    RESULT,
    TERMINATED,
}

data class BattleProjection(
    val battleId: String,
    val serverSequence: Long,
    val phase: BattlePhase,
    val roundNumber: Int,
    val totalRounds: Int = 10,
    val receivedScore: Int? = null,
    val ownFinalStrikeCount: Int? = null,
    val opponentFinalStrikeCount: Int? = null,
) {
    init {
        require(battleId.isNotBlank())
        require(serverSequence >= 0)
        require(totalRounds == 10)
        require(roundNumber in 0..totalRounds)
        require(receivedScore == null || phase == BattlePhase.RESULT)
        require(ownFinalStrikeCount == null || phase == BattlePhase.RESULT)
        require(opponentFinalStrikeCount == null || phase == BattlePhase.RESULT)
    }
}

data class BattleCommand(
    val battleId: String,
    val idempotencyKey: String,
    val expectedServerSequence: Long,
    val type: Type,
) {
    enum class Type {
        SCORE_OPPONENT,
        MARK_FAIR,
        MARK_UNFAIR,
        MUTE,
        LEAVE,
        REPORT,
        BLOCK,
    }

    init {
        require(battleId.isNotBlank())
        require(idempotencyKey.isNotBlank())
        require(expectedServerSequence >= 0)
    }
}

object BattleProjectionReducer {
    fun accept(
        current: BattleProjection?,
        incoming: BattleProjection,
    ): BattleProjection {
        require(current == null || current.battleId == incoming.battleId)
        return if (current == null || incoming.serverSequence > current.serverSequence) {
            incoming
        } else {
            current
        }
    }
}

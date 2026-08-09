// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 4bc9e1b23fb58720f08fb75a916dbcbfafaaba476f60d2bfd387401bde103764
package com.minduel.api.generated

public enum class BattleSnapshotState { LOBBY, ACTIVE, SCORING, COMPLETED, CANCELLED }

public data class BattleParticipantState(
    public val participantId: String,
    public val ready: Boolean,
    public val connected: Boolean,
    public val submittedCurrentAction: Boolean,
)

public data class SafeBattleOpponent(
    public val participantId: String,
    public val alias: String,
    public val avatarId: String,
    public val ready: Boolean,
    public val connected: Boolean,
)

public data class GetBattleSnapshotResponse(
    public val battleId: String,
    public val state: BattleSnapshotState,
    public val sequence: Long,
    public val deadline: String?,
    public val participant: BattleParticipantState,
    public val opponent: SafeBattleOpponent,
)

public interface GetBattleSnapshotApi {
    public suspend fun getBattleSnapshot(
        battleId: String,
        afterSequence: Long? = null,
        correlationId: String? = null,
    ): GetBattleSnapshotResponse
}

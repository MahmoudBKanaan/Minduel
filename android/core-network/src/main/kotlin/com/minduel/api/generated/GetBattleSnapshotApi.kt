// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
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

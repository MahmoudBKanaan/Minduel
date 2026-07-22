// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
package com.minduel.api.generated

public enum class HistoryOutcome { WIN, LOSS, DRAW, CANCELLED }
public data class HistoryCompetition(public val competitionVersionId: String, public val title: String)
public data class HistoryBattle(
    public val battleId: String, public val competition: HistoryCompetition, public val date: String,
    public val outcome: HistoryOutcome, public val rawOwnScore: Double, public val adjustedOwnScore: Double,
    public val opponentAlias: String?,
)
public data class GetHistoryResponse(public val items: List<HistoryBattle>, public val nextCursor: String?)
public interface GetHistoryApi {
    public suspend fun getHistory(
        language: String, cursor: String? = null, limit: Int = 20, correlationId: String? = null,
    ): GetHistoryResponse
}

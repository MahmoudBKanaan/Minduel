// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
package com.minduel.api.generated

public enum class AcceptMatchDecision { ACCEPT, DECLINE }

public enum class AcceptMatchState { PENDING, ACCEPTED, DECLINED, EXPIRED }

public data class AcceptMatchRequest(
    public val decision: AcceptMatchDecision,
    public val expectedLeaseVersion: Long,
)

public data class AcceptMatchResponse(
    public val matchId: String,
    public val state: AcceptMatchState,
    public val leaseExpiresAt: String,
    public val battleId: String?,
)

public interface AcceptMatchApi {
    public suspend fun acceptMatch(
        matchId: String,
        request: AcceptMatchRequest,
        idempotencyKey: String,
        correlationId: String? = null,
    ): AcceptMatchResponse
}

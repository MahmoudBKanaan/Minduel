// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 4bc9e1b23fb58720f08fb75a916dbcbfafaaba476f60d2bfd387401bde103764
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

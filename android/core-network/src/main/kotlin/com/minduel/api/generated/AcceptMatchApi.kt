// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
package com.minduel.api.generated

public enum class AcceptMatchDecision { ACCEPT, DECLINE }
public enum class AcceptMatchState { PENDING, ACCEPTED, DECLINED, EXPIRED }
public data class AcceptMatchRequest(public val decision: AcceptMatchDecision, public val expectedLeaseVersion: Long)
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

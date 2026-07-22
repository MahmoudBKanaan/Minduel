// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
package com.minduel.api.generated

public enum class SessionRiskState { NORMAL, ELEVATED, HIGH }
public data class SessionSummary(
    public val sessionId: String,
    public val deviceName: String,
    public val createdAt: String,
    public val lastSeenAt: String,
    public val current: Boolean,
    public val riskState: SessionRiskState,
)
public data class ListSessionsResponse(public val sessions: List<SessionSummary>)

public interface ListSessionsApi {
    public suspend fun listSessions(correlationId: String? = null): ListSessionsResponse
}

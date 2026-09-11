// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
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

public data class ListSessionsResponse(
    public val sessions: List<SessionSummary>,
)

public interface ListSessionsApi {
    public suspend fun listSessions(correlationId: String? = null): ListSessionsResponse
}

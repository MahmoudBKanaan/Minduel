// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 4bc9e1b23fb58720f08fb75a916dbcbfafaaba476f60d2bfd387401bde103764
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

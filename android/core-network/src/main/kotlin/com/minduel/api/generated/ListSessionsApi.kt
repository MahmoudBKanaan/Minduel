// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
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

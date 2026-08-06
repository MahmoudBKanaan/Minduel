// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
package com.minduel.api.generated

public data class RefreshSessionRequest(
    public val refreshToken: String,
    public val deviceId: String,
)

public data class RefreshSessionResponse(
    public val accessToken: String,
    public val accessTokenExpiresAt: String,
    public val refreshToken: String,
    public val sessionId: String,
)

public interface RefreshSessionApi {
    public suspend fun refreshSession(
        request: RefreshSessionRequest,
        idempotencyKey: String,
        correlationId: String? = null,
    ): RefreshSessionResponse
}

// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 4bc9e1b23fb58720f08fb75a916dbcbfafaaba476f60d2bfd387401bde103764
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

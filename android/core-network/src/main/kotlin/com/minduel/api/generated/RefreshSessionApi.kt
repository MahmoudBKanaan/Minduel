// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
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

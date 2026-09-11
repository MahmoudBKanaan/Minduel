// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
package com.minduel.api.generated

public data class LogoutRequest(
    public val sessionId: String,
)

public data class LogoutResponse(
    public val loggedOut: Boolean,
)

public interface LogoutApi {
    public suspend fun logout(
        request: LogoutRequest,
        idempotencyKey: String,
        correlationId: String? = null,
    ): LogoutResponse
}

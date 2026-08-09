// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 4bc9e1b23fb58720f08fb75a916dbcbfafaaba476f60d2bfd387401bde103764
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

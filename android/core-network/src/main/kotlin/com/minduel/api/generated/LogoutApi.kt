// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
package com.minduel.api.generated

public data class LogoutRequest(public val sessionId: String)
public data class LogoutResponse(public val loggedOut: Boolean)

public interface LogoutApi {
    public suspend fun logout(
        request: LogoutRequest,
        idempotencyKey: String,
        correlationId: String? = null,
    ): LogoutResponse
}

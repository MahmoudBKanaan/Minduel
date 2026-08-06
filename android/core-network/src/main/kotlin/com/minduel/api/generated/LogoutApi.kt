// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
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

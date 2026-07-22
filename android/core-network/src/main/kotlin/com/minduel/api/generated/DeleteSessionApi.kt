// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
package com.minduel.api.generated

public data class DeleteSessionRequest(public val sessionId: String)
public data class DeleteSessionResponse(public val terminated: Boolean)

public interface DeleteSessionApi {
    public suspend fun deleteSession(
        request: DeleteSessionRequest,
        idempotencyKey: String,
        correlationId: String? = null,
    ): DeleteSessionResponse
}

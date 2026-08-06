// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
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

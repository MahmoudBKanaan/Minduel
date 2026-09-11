// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
package com.minduel.api.generated

public data class DeleteSessionRequest(
    public val sessionId: String,
)

public data class DeleteSessionResponse(
    public val terminated: Boolean,
)

public interface DeleteSessionApi {
    public suspend fun deleteSession(
        request: DeleteSessionRequest,
        idempotencyKey: String,
        correlationId: String? = null,
    ): DeleteSessionResponse
}

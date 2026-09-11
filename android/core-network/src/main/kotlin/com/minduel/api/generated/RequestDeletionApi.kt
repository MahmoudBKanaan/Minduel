// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
package com.minduel.api.generated

public data class RequestDeletionRequest(
    public val reason: String? = null,
    public val recentAuthenticationToken: String,
    public val confirmationText: String = "DELETE MY ACCOUNT",
)

public data class RequestDeletionResponse(
    public val requestId: String,
    public val status: String,
    public val effectiveRestrictionAt: String,
    public val recoveryWindowEndsAt: String,
)

public interface RequestDeletionApi {
    public suspend fun requestDeletion(
        request: RequestDeletionRequest,
        idempotencyKey: String,
        correlationId: String? = null,
    ): RequestDeletionResponse
}

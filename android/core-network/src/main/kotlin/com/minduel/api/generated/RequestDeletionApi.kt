// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 4bc9e1b23fb58720f08fb75a916dbcbfafaaba476f60d2bfd387401bde103764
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

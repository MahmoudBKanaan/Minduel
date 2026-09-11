// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
package com.minduel.api.generated

public data class CreateAppealRequest(
    public val moderationActionId: String,
    public val statement: String,
)

public data class CreateAppealResponse(
    public val appealId: String,
    public val status: String,
    public val submittedAt: String,
)

public interface CreateAppealApi {
    public suspend fun createAppeal(
        request: CreateAppealRequest,
        idempotencyKey: String,
        correlationId: String? = null,
    ): CreateAppealResponse
}

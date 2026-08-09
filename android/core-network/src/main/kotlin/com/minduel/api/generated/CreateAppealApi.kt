// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 4bc9e1b23fb58720f08fb75a916dbcbfafaaba476f60d2bfd387401bde103764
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

// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 4bc9e1b23fb58720f08fb75a916dbcbfafaaba476f60d2bfd387401bde103764
package com.minduel.api.generated

public data class SaveAssessmentResponseRequest(
    public val itemId: String,
    public val assessmentVersionId: String,
    public val answer: Int,
    public val clientRevision: Long,
)

public data class SaveAssessmentResponseResponse(
    public val itemId: String,
    public val answer: Int,
    public val savedAt: String,
    public val serverRevision: Long,
    public val progress: AssessmentProgress,
)

public interface SaveAssessmentResponseApi {
    public suspend fun saveAssessmentResponse(
        request: SaveAssessmentResponseRequest,
        idempotencyKey: String,
        correlationId: String? = null,
    ): SaveAssessmentResponseResponse
}

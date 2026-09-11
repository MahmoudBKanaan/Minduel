// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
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

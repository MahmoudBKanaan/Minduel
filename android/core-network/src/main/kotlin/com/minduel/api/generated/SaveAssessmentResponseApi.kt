// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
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

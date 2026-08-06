// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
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

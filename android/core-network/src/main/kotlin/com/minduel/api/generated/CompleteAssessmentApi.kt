// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
package com.minduel.api.generated

public enum class AssessmentQualityState { VALID, REVIEW_REQUIRED, RETAKE_REQUIRED }
public data class CompleteAssessmentRequest(
    public val assessmentVersionId: String,
    public val expectedRevision: Long,
)
public data class CompleteAssessmentResponse(
    public val vectorVersionId: String,
    public val qualityState: AssessmentQualityState,
    public val completedAt: String,
    public val matchingEligible: Boolean,
)

public interface CompleteAssessmentApi {
    public suspend fun completeAssessment(
        request: CompleteAssessmentRequest,
        idempotencyKey: String,
        correlationId: String? = null,
    ): CompleteAssessmentResponse
}

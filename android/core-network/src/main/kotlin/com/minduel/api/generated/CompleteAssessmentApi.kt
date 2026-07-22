// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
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

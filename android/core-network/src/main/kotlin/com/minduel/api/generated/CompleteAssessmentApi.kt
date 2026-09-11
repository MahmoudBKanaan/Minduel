// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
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

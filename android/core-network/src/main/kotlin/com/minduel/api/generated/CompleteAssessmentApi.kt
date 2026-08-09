// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 4bc9e1b23fb58720f08fb75a916dbcbfafaaba476f60d2bfd387401bde103764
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

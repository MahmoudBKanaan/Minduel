// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 4bc9e1b23fb58720f08fb75a916dbcbfafaaba476f60d2bfd387401bde103764
package com.minduel.api.generated

public enum class AssessmentLanguage { en, ar }

public data class AssessmentProgress(
    public val answeredItems: Int,
    public val nextOrder: Int?,
    public val complete: Boolean,
)

public data class AssessmentItem(
    public val id: String,
    public val order: Int,
    public val wording: String,
    public val optionA: String,
    public val optionB: String,
)

public data class GetAssessmentResponse(
    public val assessmentVersionId: String,
    public val totalItems: Int,
    public val progress: AssessmentProgress,
    public val items: List<AssessmentItem>,
)

public interface GetAssessmentApi {
    public suspend fun getAssessment(
        language: AssessmentLanguage,
        correlationId: String? = null,
    ): GetAssessmentResponse
}

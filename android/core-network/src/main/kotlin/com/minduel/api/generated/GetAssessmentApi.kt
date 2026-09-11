// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
package com.minduel.api.generated

public enum class AssessmentLanguage { en, ar }

public data class AssessmentProgress(
    public val answeredItems: Int,
    public val nextOrder: Int?,
    public val complete: Boolean,
    public val serverRevision: Long = answeredItems.toLong(),
    public val batchStartOrder: Int = 1,
    public val batchEndOrder: Int = 8,
    public val gameReady: Boolean = false,
)

public data class AssessmentItem(
    public val id: String,
    public val order: Int,
    public val wording: String,
    public val optionA: String,
    public val optionB: String,
    public val dimensionId: Int = (order - 1) / 4 + 1,
    public val savedAnswer: Int? = null,
    public val contentLanguage: String = "en",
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

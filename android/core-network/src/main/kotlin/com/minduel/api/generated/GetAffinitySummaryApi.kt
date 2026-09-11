// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
package com.minduel.api.generated

public enum class AffinitySummaryLanguage { en, ar }

public enum class AffinityConfidenceBand { LOW, MEDIUM, HIGH }

public data class AffinitySummarySection(
    public val id: String,
    public val title: String,
    public val body: String,
)

public data class GetAffinitySummaryResponse(
    public val vectorVersionId: String,
    public val summarySections: List<AffinitySummarySection>,
    public val confidenceBand: AffinityConfidenceBand,
    public val qualityNotice: String,
    public val matchingUse: Boolean,
    public val retakeAllowedAt: String?,
)

public interface GetAffinitySummaryApi {
    public suspend fun getAffinitySummary(
        language: AffinitySummaryLanguage,
        correlationId: String? = null,
    ): GetAffinitySummaryResponse
}

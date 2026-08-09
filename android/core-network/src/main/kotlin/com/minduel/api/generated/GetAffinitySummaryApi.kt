// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 4bc9e1b23fb58720f08fb75a916dbcbfafaaba476f60d2bfd387401bde103764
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

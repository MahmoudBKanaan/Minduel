// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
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

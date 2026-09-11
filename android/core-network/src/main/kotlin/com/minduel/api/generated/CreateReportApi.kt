// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
package com.minduel.api.generated

public enum class ReportContextType { BATTLE, PROFILE, HISTORY }

public data class CreateReportRequest(
    public val reasonCode: String,
    public val contextType: ReportContextType,
    public val battleId: String? = null,
    public val targetParticipantId: String,
    public val note: String,
    public val blockAlso: Boolean,
)

public data class CreateReportResponse(
    public val reportId: String,
    public val status: String,
    public val submittedAt: String,
    public val blockId: String?,
)

public interface CreateReportApi {
    public suspend fun createReport(
        request: CreateReportRequest,
        idempotencyKey: String,
        correlationId: String? = null,
    ): CreateReportResponse
}

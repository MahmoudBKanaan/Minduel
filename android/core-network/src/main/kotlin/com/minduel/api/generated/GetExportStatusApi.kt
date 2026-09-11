// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
package com.minduel.api.generated

public enum class ExportStatus { REQUESTED, PROCESSING, READY, EXPIRED, FAILED }

public data class GetExportStatusResponse(
    public val requestId: String,
    public val status: ExportStatus,
    public val requestedAt: String,
    public val expiresAt: String?,
    public val downloadUrl: String?,
)

public interface GetExportStatusApi {
    public suspend fun getExportStatus(
        requestId: String? = null,
        correlationId: String? = null,
    ): GetExportStatusResponse
}

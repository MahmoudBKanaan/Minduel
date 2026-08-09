// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 4bc9e1b23fb58720f08fb75a916dbcbfafaaba476f60d2bfd387401bde103764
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

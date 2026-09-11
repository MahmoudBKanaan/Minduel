// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
package com.minduel.api.generated

public data class RequestExportRequest(
    public val format: String = "JSON_ZIP",
    public val recentAuthenticationToken: String,
)

public data class RequestExportResponse(
    public val requestId: String,
    public val status: String,
    public val requestedAt: String,
)

public interface RequestExportApi {
    public suspend fun requestExport(
        request: RequestExportRequest,
        idempotencyKey: String,
        correlationId: String? = null,
    ): RequestExportResponse
}

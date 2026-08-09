// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 4bc9e1b23fb58720f08fb75a916dbcbfafaaba476f60d2bfd387401bde103764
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

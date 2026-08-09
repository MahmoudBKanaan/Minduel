// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 4bc9e1b23fb58720f08fb75a916dbcbfafaaba476f60d2bfd387401bde103764
package com.minduel.api.generated

public data class GetOperationalStatusResponse(
    public val maintenanceMode: Boolean,
    public val degradedFeatures: List<String>,
    public val minimumProtocolVersion: String,
    public val serverTime: String,
    public val messageKey: String,
)

public interface GetOperationalStatusApi {
    public suspend fun getOperationalStatus(
        clientProtocolVersion: String,
        correlationId: String? = null,
    ): GetOperationalStatusResponse
}

// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
package com.minduel.api.generated
public data class RequestExportRequest(public val format:String="JSON_ZIP",public val recentAuthenticationToken:String)
public data class RequestExportResponse(public val requestId:String,public val status:String,public val requestedAt:String)
public interface RequestExportApi{public suspend fun requestExport(request:RequestExportRequest,idempotencyKey:String,correlationId:String?=null):RequestExportResponse}

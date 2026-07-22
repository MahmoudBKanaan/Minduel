// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
package com.minduel.api.generated
public data class RequestExportRequest(public val format:String="JSON_ZIP",public val recentAuthenticationToken:String)
public data class RequestExportResponse(public val requestId:String,public val status:String,public val requestedAt:String)
public interface RequestExportApi{public suspend fun requestExport(request:RequestExportRequest,idempotencyKey:String,correlationId:String?=null):RequestExportResponse}

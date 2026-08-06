// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
package com.minduel.api.generated
public enum class ExportStatus{REQUESTED,PROCESSING,READY,EXPIRED,FAILED}
public data class GetExportStatusResponse(public val requestId:String,public val status:ExportStatus,public val requestedAt:String,public val expiresAt:String?,public val downloadUrl:String?)
public interface GetExportStatusApi{public suspend fun getExportStatus(requestId:String?=null,correlationId:String?=null):GetExportStatusResponse}

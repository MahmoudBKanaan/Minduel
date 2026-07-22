// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
package com.minduel.api.generated
public enum class ExportStatus{REQUESTED,PROCESSING,READY,EXPIRED,FAILED}
public data class GetExportStatusResponse(public val requestId:String,public val status:ExportStatus,public val requestedAt:String,public val expiresAt:String?,public val downloadUrl:String?)
public interface GetExportStatusApi{public suspend fun getExportStatus(requestId:String?=null,correlationId:String?=null):GetExportStatusResponse}

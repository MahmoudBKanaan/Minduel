// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
package com.minduel.api.generated
public enum class DeletionStatus{NONE,REQUESTED,RESTRICTED,PROCESSING,COMPLETED,RECOVERED}
public data class GetDeletionStatusResponse(public val requestId:String?,public val status:DeletionStatus,public val retainedScopeSummary:List<String>,public val completedAt:String?)
public interface GetDeletionStatusApi{public suspend fun getDeletionStatus(correlationId:String?=null):GetDeletionStatusResponse}

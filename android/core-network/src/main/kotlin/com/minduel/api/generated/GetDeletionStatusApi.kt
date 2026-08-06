// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
package com.minduel.api.generated
public enum class DeletionStatus{NONE,REQUESTED,RESTRICTED,PROCESSING,COMPLETED,RECOVERED}
public data class GetDeletionStatusResponse(public val requestId:String?,public val status:DeletionStatus,public val retainedScopeSummary:List<String>,public val completedAt:String?)
public interface GetDeletionStatusApi{public suspend fun getDeletionStatus(correlationId:String?=null):GetDeletionStatusResponse}

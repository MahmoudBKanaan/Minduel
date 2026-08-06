// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
package com.minduel.api.generated
public enum class ReportContextType { BATTLE, PROFILE, HISTORY }
public data class CreateReportRequest(public val reasonCode:String,public val contextType:ReportContextType,public val battleId:String?=null,public val targetParticipantId:String,public val note:String,public val blockAlso:Boolean)
public data class CreateReportResponse(public val reportId:String,public val status:String,public val submittedAt:String,public val blockId:String?)
public interface CreateReportApi{public suspend fun createReport(request:CreateReportRequest,idempotencyKey:String,correlationId:String?=null):CreateReportResponse}

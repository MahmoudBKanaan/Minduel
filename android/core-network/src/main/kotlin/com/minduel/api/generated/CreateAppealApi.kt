// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
package com.minduel.api.generated
public data class CreateAppealRequest(public val moderationActionId:String,public val statement:String)
public data class CreateAppealResponse(public val appealId:String,public val status:String,public val submittedAt:String)
public interface CreateAppealApi{public suspend fun createAppeal(request:CreateAppealRequest,idempotencyKey:String,correlationId:String?=null):CreateAppealResponse}

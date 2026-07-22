// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
package com.minduel.api.generated
public data class CreateAppealRequest(public val moderationActionId:String,public val statement:String)
public data class CreateAppealResponse(public val appealId:String,public val status:String,public val submittedAt:String)
public interface CreateAppealApi{public suspend fun createAppeal(request:CreateAppealRequest,idempotencyKey:String,correlationId:String?=null):CreateAppealResponse}

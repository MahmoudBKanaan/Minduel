// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
package com.minduel.api.generated
public data class RequestDeletionRequest(public val reason:String?=null,public val recentAuthenticationToken:String,public val confirmationText:String="DELETE MY ACCOUNT")
public data class RequestDeletionResponse(public val requestId:String,public val status:String,public val effectiveRestrictionAt:String,public val recoveryWindowEndsAt:String)
public interface RequestDeletionApi{public suspend fun requestDeletion(request:RequestDeletionRequest,idempotencyKey:String,correlationId:String?=null):RequestDeletionResponse}

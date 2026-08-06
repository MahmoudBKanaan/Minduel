// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
package com.minduel.api.generated
public data class RequestDeletionRequest(public val reason:String?=null,public val recentAuthenticationToken:String,public val confirmationText:String="DELETE MY ACCOUNT")
public data class RequestDeletionResponse(public val requestId:String,public val status:String,public val effectiveRestrictionAt:String,public val recoveryWindowEndsAt:String)
public interface RequestDeletionApi{public suspend fun requestDeletion(request:RequestDeletionRequest,idempotencyKey:String,correlationId:String?=null):RequestDeletionResponse}

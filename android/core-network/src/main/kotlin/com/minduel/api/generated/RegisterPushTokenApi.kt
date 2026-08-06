// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
package com.minduel.api.generated
public data class RegisterPushTokenRequest(public val deviceId:String,public val provider:String="FCM",public val token:String,public val appVersion:String)
public data class RegisterPushTokenResponse(public val registered:Boolean,public val tokenId:String)
public interface RegisterPushTokenApi{public suspend fun registerPushToken(request:RegisterPushTokenRequest,idempotencyKey:String,correlationId:String?=null):RegisterPushTokenResponse}

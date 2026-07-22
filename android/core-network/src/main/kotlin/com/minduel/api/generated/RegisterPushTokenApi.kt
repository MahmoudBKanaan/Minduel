// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
package com.minduel.api.generated
public data class RegisterPushTokenRequest(public val deviceId:String,public val provider:String="FCM",public val token:String,public val appVersion:String)
public data class RegisterPushTokenResponse(public val registered:Boolean,public val tokenId:String)
public interface RegisterPushTokenApi{public suspend fun registerPushToken(request:RegisterPushTokenRequest,idempotencyKey:String,correlationId:String?=null):RegisterPushTokenResponse}

// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
package com.minduel.api.generated
public data class GetNotificationPreferencesResponse(public val match:Boolean,public val accountSecurity:Boolean,public val moderation:Boolean,public val operations:Boolean,public val marketing:Boolean,public val version:Long)
public interface GetNotificationPreferencesApi{public suspend fun getNotificationPreferences(correlationId:String?=null):GetNotificationPreferencesResponse}

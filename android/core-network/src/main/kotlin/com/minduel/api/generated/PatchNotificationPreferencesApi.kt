// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
package com.minduel.api.generated
public data class PatchNotificationPreferencesRequest(public val match:Boolean,public val accountSecurity:Boolean,public val moderation:Boolean,public val operations:Boolean,public val marketing:Boolean,public val expectedVersion:Long)
public data class PatchNotificationPreferencesResponse(public val match:Boolean,public val accountSecurity:Boolean,public val moderation:Boolean,public val operations:Boolean,public val marketing:Boolean,public val version:Long)
public interface PatchNotificationPreferencesApi{public suspend fun patchNotificationPreferences(request:PatchNotificationPreferencesRequest,idempotencyKey:String,correlationId:String?=null):PatchNotificationPreferencesResponse}

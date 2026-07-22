// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
package com.minduel.api.generated
public data class GetOperationalStatusResponse(public val maintenanceMode:Boolean,public val degradedFeatures:List<String>,public val minimumProtocolVersion:String,public val serverTime:String,public val messageKey:String)
public interface GetOperationalStatusApi{public suspend fun getOperationalStatus(clientProtocolVersion:String,correlationId:String?=null):GetOperationalStatusResponse}

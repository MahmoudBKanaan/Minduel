// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
package com.minduel.api.generated
public data class JoinCompetitionQueueRequest(public val competitionVersionId:String,public val language:String,public val protocolVersion:String,public val microphoneReady:Boolean,public val networkClass:String)
public data class JoinCompetitionQueueResponse(public val queueMembershipId:String,public val joinedAt:String,public val partition:String,public val status:String)
public interface JoinCompetitionQueueApi{public suspend fun joinCompetitionQueue(request:JoinCompetitionQueueRequest,idempotencyKey:String,correlationId:String?=null):JoinCompetitionQueueResponse}

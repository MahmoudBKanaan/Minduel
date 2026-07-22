// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
package com.minduel.api.generated
public data class JoinCompetitionQueueRequest(public val competitionVersionId:String,public val language:String,public val protocolVersion:String,public val microphoneReady:Boolean,public val networkClass:String)
public data class JoinCompetitionQueueResponse(public val queueMembershipId:String,public val joinedAt:String,public val partition:String,public val status:String)
public interface JoinCompetitionQueueApi{public suspend fun joinCompetitionQueue(request:JoinCompetitionQueueRequest,idempotencyKey:String,correlationId:String?=null):JoinCompetitionQueueResponse}

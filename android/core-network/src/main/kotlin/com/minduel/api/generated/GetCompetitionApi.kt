// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
package com.minduel.api.generated
public data class GetCompetitionResponse(public val id:String,public val conceptualId:String,public val version:Int,public val title:String,public val description:String,public val examples:List<String>,public val difficulty:CompetitionDifficulty,public val duration:Int,public val warnings:List<String>,public val activityBucket:CatalogueActivityBucket,public val joinable:Boolean)
public interface GetCompetitionApi{public suspend fun getCompetition(competitionVersionId:String,language:String,correlationId:String?=null):GetCompetitionResponse}

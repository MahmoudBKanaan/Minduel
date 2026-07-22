// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
package com.minduel.api.generated
public enum class CompetitionDifficulty { BEGINNER, INTERMEDIATE, ADVANCED }
public enum class CatalogueActivityBucket { QUIET, MODERATE, ACTIVE }
public data class CompetitionSummary(public val competitionId:String,public val competitionVersionId:String,public val title:String,public val summary:String,public val category:String,public val difficulty:CompetitionDifficulty,public val warnings:List<String>)
public data class ListCompetitionsResponse(public val items:List<CompetitionSummary>,public val nextCursor:String?,public val activityBucket:CatalogueActivityBucket)
public interface ListCompetitionsApi { public suspend fun listCompetitions(language:String,cursor:String?=null,limit:Int=20,search:String?=null,categories:List<String> = emptyList(),difficulty:CompetitionDifficulty?=null,warningsExcluded:List<String> = emptyList(),correlationId:String?=null):ListCompetitionsResponse }

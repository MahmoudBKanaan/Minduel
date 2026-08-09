// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 4bc9e1b23fb58720f08fb75a916dbcbfafaaba476f60d2bfd387401bde103764
package com.minduel.api.generated

public data class JoinCompetitionQueueRequest(
    public val competitionVersionId: String,
    public val language: String,
    public val protocolVersion: String,
    public val microphoneReady: Boolean,
    public val networkClass: String,
)

public data class JoinCompetitionQueueResponse(
    public val queueMembershipId: String,
    public val joinedAt: String,
    public val partition: String,
    public val status: String,
)

public interface JoinCompetitionQueueApi {
    public suspend fun joinCompetitionQueue(
        request: JoinCompetitionQueueRequest,
        idempotencyKey: String,
        correlationId: String? = null,
    ): JoinCompetitionQueueResponse
}

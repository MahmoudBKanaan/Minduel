// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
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

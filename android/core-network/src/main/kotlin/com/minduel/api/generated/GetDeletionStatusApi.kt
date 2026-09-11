// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
package com.minduel.api.generated

public enum class DeletionStatus { NONE, REQUESTED, RESTRICTED, PROCESSING, COMPLETED, RECOVERED }

public data class GetDeletionStatusResponse(
    public val requestId: String?,
    public val status: DeletionStatus,
    public val retainedScopeSummary: List<String>,
    public val completedAt: String?,
)

public interface GetDeletionStatusApi {
    public suspend fun getDeletionStatus(correlationId: String? = null): GetDeletionStatusResponse
}

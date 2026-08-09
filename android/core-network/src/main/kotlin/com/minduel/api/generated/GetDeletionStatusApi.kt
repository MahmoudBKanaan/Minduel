// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 4bc9e1b23fb58720f08fb75a916dbcbfafaaba476f60d2bfd387401bde103764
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

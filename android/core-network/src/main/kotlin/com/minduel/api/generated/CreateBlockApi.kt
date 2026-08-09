// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 4bc9e1b23fb58720f08fb75a916dbcbfafaaba476f60d2bfd387401bde103764
package com.minduel.api.generated

public enum class BlockContextType { BATTLE, REPORT, HISTORY }

public data class CreateBlockRequest(
    public val targetParticipantId: String,
    public val contextType: BlockContextType,
    public val contextId: String,
)

public data class CreateBlockResponse(
    public val blockId: String,
    public val createdAt: String,
    public val active: Boolean,
)

public interface CreateBlockApi {
    public suspend fun createBlock(
        request: CreateBlockRequest,
        idempotencyKey: String,
        correlationId: String? = null,
    ): CreateBlockResponse
}

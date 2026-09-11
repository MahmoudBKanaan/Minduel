// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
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

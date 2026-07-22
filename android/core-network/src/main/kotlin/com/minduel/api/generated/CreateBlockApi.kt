// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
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

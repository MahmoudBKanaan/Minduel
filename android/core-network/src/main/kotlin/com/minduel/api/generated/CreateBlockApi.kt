// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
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

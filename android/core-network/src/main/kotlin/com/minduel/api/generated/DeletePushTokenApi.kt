// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
package com.minduel.api.generated

public data class DeletePushTokenResponse(
    public val deleted: Boolean,
)

public interface DeletePushTokenApi {
    public suspend fun deletePushToken(
        tokenId: String,
        correlationId: String? = null,
    ): DeletePushTokenResponse
}

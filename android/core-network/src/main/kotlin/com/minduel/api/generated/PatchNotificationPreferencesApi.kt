// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
package com.minduel.api.generated

public data class PatchNotificationPreferencesRequest(
    public val match: Boolean,
    public val accountSecurity: Boolean,
    public val moderation: Boolean,
    public val operations: Boolean,
    public val marketing: Boolean,
    public val expectedVersion: Long,
)

public data class PatchNotificationPreferencesResponse(
    public val match: Boolean,
    public val accountSecurity: Boolean,
    public val moderation: Boolean,
    public val operations: Boolean,
    public val marketing: Boolean,
    public val version: Long,
)

public interface PatchNotificationPreferencesApi {
    public suspend fun patchNotificationPreferences(
        request: PatchNotificationPreferencesRequest,
        idempotencyKey: String,
        correlationId: String? = null,
    ): PatchNotificationPreferencesResponse
}

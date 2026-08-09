// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 4bc9e1b23fb58720f08fb75a916dbcbfafaaba476f60d2bfd387401bde103764
package com.minduel.api.generated

public data class GetNotificationPreferencesResponse(
    public val match: Boolean,
    public val accountSecurity: Boolean,
    public val moderation: Boolean,
    public val operations: Boolean,
    public val marketing: Boolean,
    public val version: Long,
)

public interface GetNotificationPreferencesApi {
    public suspend fun getNotificationPreferences(correlationId: String? = null): GetNotificationPreferencesResponse
}

// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 4bc9e1b23fb58720f08fb75a916dbcbfafaaba476f60d2bfd387401bde103764
package com.minduel.api.generated

public data class RegisterPushTokenRequest(
    public val deviceId: String,
    public val provider: String = "FCM",
    public val token: String,
    public val appVersion: String,
)

public data class RegisterPushTokenResponse(
    public val registered: Boolean,
    public val tokenId: String,
)

public interface RegisterPushTokenApi {
    public suspend fun registerPushToken(
        request: RegisterPushTokenRequest,
        idempotencyKey: String,
        correlationId: String? = null,
    ): RegisterPushTokenResponse
}

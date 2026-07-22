// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
package com.minduel.api.generated

public data class MagicLinkRedeemRequest(
    public val token: String,
    public val deviceId: String,
    public val deviceName: String,
)

public data class MagicLinkRedeemResponse(
    public val accountId: String,
    public val accessToken: String,
    public val accessTokenExpiresAt: String,
    public val refreshToken: String,
    public val sessionId: String,
    public val onboardingState: ProviderLoginOnboardingState,
)

public interface MagicLinkRedeemApi {
    public suspend fun magicLinkRedeem(
        request: MagicLinkRedeemRequest,
        idempotencyKey: String,
        correlationId: String? = null,
    ): MagicLinkRedeemResponse
}

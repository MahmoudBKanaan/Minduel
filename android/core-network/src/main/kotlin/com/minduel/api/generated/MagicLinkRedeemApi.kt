// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 4bc9e1b23fb58720f08fb75a916dbcbfafaaba476f60d2bfd387401bde103764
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

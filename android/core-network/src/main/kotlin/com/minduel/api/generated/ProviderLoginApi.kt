// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 4bc9e1b23fb58720f08fb75a916dbcbfafaaba476f60d2bfd387401bde103764
package com.minduel.api.generated

public enum class ProviderLoginProvider { GOOGLE, PASSKEY }

public enum class ProviderLoginLanguage { en, ar }

public enum class ProviderLoginOnboardingState {
    REQUIRES_POLICIES,
    REQUIRES_PROFILE,
    REQUIRES_ASSESSMENT,
    COMPLETE,
}

public data class ProviderLoginRequest(
    public val provider: ProviderLoginProvider,
    public val assertion: String,
    public val nonce: String,
    public val deviceId: String,
    public val deviceName: String,
    public val language: ProviderLoginLanguage,
)

public data class ProviderLoginResponse(
    public val accountId: String,
    public val accessToken: String,
    public val accessTokenExpiresAt: String,
    public val refreshToken: String,
    public val sessionId: String,
    public val onboardingState: ProviderLoginOnboardingState,
    public val requiredPolicyVersions: Map<String, String>,
)

public interface ProviderLoginApi {
    public suspend fun providerLogin(
        request: ProviderLoginRequest,
        idempotencyKey: String,
        correlationId: String? = null,
    ): ProviderLoginResponse
}

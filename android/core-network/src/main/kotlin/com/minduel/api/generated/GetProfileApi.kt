// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
package com.minduel.api.generated

public enum class ProfileLanguage { en, ar }

public enum class ProfileContentBoundary {
    POLITICS,
    RELIGION,
    RELATIONSHIPS,
    SEXUAL_CONTENT,
    SUBSTANCE_USE,
    GAMBLING,
}

public data class ProfileOptionalFields(
    public val countryBand: String?,
    public val education: String?,
    public val interests: List<String>,
    public val selfDescription: String?,
)

public data class ProfileVisibilitySettings(
    public val countryBand: Boolean,
    public val education: Boolean,
    public val interests: Boolean,
    public val selfDescription: Boolean,
)

public data class ProfileMatchingSettings(
    public val affinityVector: Boolean,
    public val interests: Boolean,
)

public data class GetProfileResponse(
    public val alias: String,
    public val avatarId: String,
    public val optionalFields: ProfileOptionalFields,
    public val visibilitySettings: ProfileVisibilitySettings,
    public val matchingSettings: ProfileMatchingSettings,
    public val language: ProfileLanguage,
    public val contentBoundaries: List<ProfileContentBoundary>,
)

public interface GetProfileApi {
    public suspend fun getProfile(correlationId: String? = null): GetProfileResponse
}

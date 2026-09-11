// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
package com.minduel.api.generated

public data class ProfileVisibilityPatch(
    public val countryBand: Boolean? = null,
    public val educationBand: Boolean? = null,
    public val interests: Boolean? = null,
    public val bio: Boolean? = null,
)

public data class ProfileMatchingUsePatch(
    public val affinityVector: Boolean? = null,
    public val interests: Boolean? = null,
)

public data class PatchProfileRequest(
    public val alias: String? = null,
    public val avatarId: String? = null,
    public val bio: String? = null,
    public val countryBand: String? = null,
    public val educationBand: String? = null,
    public val interests: List<String>? = null,
    public val visibility: ProfileVisibilityPatch? = null,
    public val matchingUse: ProfileMatchingUsePatch? = null,
    public val contentBoundaries: List<ProfileContentBoundary>? = null,
)

public data class PatchProfileResponse(
    public val alias: String,
    public val avatarId: String,
    public val optionalFields: ProfileOptionalFields,
    public val visibilitySettings: ProfileVisibilitySettings,
    public val matchingSettings: ProfileMatchingSettings,
    public val language: ProfileLanguage,
    public val contentBoundaries: List<ProfileContentBoundary>,
    public val version: Long,
)

public interface PatchProfileApi {
    public suspend fun patchProfile(
        request: PatchProfileRequest,
        idempotencyKey: String,
        correlationId: String? = null,
    ): PatchProfileResponse
}

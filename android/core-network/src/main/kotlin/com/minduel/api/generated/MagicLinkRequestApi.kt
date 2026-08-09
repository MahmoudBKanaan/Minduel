// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 4bc9e1b23fb58720f08fb75a916dbcbfafaaba476f60d2bfd387401bde103764
package com.minduel.api.generated

public enum class MagicLinkLanguage { en, ar }

public data class MagicLinkRequestRequest(
    public val email: String,
    public val language: MagicLinkLanguage,
    public val redirectNonce: String,
)

public data class MagicLinkRequestResponse(
    public val accepted: Boolean,
    public val cooldownSeconds: Int,
)

public interface MagicLinkRequestApi {
    public suspend fun magicLinkRequest(
        request: MagicLinkRequestRequest,
        idempotencyKey: String,
        correlationId: String? = null,
    ): MagicLinkRequestResponse
}

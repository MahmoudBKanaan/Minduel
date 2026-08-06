// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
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

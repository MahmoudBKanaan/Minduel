// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
package com.minduel.api.generated

public enum class PolicyLanguage { en, ar }

public enum class PolicyType { TERMS, PRIVACY_NOTICE, COMMUNITY_RULES }

public data class PolicyDocument(
    public val type: PolicyType,
    public val version: String,
    public val title: String,
    public val body: String,
    public val mandatory: Boolean,
    public val publishedAt: String,
    public val hash: String,
)

public data class ListPoliciesResponse(
    public val policies: List<PolicyDocument>,
)

public interface ListPoliciesApi {
    public suspend fun listPolicies(
        language: PolicyLanguage,
        correlationId: String? = null,
    ): ListPoliciesResponse
}

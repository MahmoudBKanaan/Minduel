// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 4bc9e1b23fb58720f08fb75a916dbcbfafaaba476f60d2bfd387401bde103764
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

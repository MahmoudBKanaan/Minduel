// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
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
public data class ListPoliciesResponse(public val policies: List<PolicyDocument>)

public interface ListPoliciesApi {
    public suspend fun listPolicies(
        language: PolicyLanguage,
        correlationId: String? = null,
    ): ListPoliciesResponse
}

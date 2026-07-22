// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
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

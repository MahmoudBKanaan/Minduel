package com.minduel.feature.consent

/**
 * In-memory cache of **public** policy documents only (per language). Rejects material that looks
 * private (account ids, tokens, evidence blobs).
 */
class PolicyCache {
    private val byLanguage = linkedMapOf<String, List<PublicPolicyDocument>>()

    @Synchronized
    fun replacePublicPolicies(
        language: String,
        policies: List<PublicPolicyDocument>,
    ) {
        require(language == "en" || language == "ar") { "language must be en or ar" }
        policies.forEach { requirePublicOnly(it) }
        // Defensive copy — only public policy fields.
        byLanguage[language] = policies.map { it.copy() }
    }

    @Synchronized
    fun publicPolicies(language: String): List<PublicPolicyDocument> = byLanguage[language].orEmpty().map { it.copy() }

    @Synchronized
    fun clear() {
        byLanguage.clear()
    }

    @Synchronized
    fun activeVersion(
        language: String,
        type: String,
    ): PublicPolicyDocument? = publicPolicies(language).firstOrNull { it.type == type }

    private fun requirePublicOnly(document: PublicPolicyDocument) {
        val blob =
            listOf(document.type, document.version, document.title, document.body, document.contentHash)
                .joinToString(" ")
                .lowercase()
        // Cache must never hold private account/session/evidence material.
        val prohibited =
            listOf(
                "account_id",
                "accountid",
                "refresh_token",
                "accesstoken",
                "evidence_json",
                "date_of_birth",
                "password",
            )
        require(prohibited.none { blob.contains(it) }) {
            "PolicyCache accepts public policy documents only"
        }
    }
}

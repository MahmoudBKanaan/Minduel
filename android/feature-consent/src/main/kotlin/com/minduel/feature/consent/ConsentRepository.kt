package com.minduel.feature.consent

/** Remote surface for public policies and the account's own consent mutations. */
interface ConsentRemoteSource {
    fun fetchPublicPolicies(language: String): List<PublicPolicyDocument>

    fun recordOwnConsent(
        consentType: String,
        policyVersion: String,
        decision: ConsentDecision,
        language: String,
        evidenceContext: String,
        idempotencyKey: String,
    ): OwnConsentState
}

/**
 * Consent repository: caches public policy documents and the device owner's consent state only
 * (KB client privacy — no third-party consent caches).
 */
class ConsentRepository(
    private val remote: ConsentRemoteSource,
    private val policyCache: PolicyCache = PolicyCache(),
) {
    private val ownConsentByType = linkedMapOf<String, OwnConsentState>()

    @Synchronized
    fun refreshPublicPolicies(language: String): List<PublicPolicyDocument> {
        val policies = remote.fetchPublicPolicies(language)
        policyCache.replacePublicPolicies(language, policies)
        return policyCache.publicPolicies(language)
    }

    @Synchronized
    fun cachedPublicPolicies(language: String): List<PublicPolicyDocument> = policyCache.publicPolicies(language)

    @Synchronized
    fun recordOwnConsent(
        consentType: String,
        policyVersion: String,
        decision: ConsentDecision,
        language: String,
        evidenceContext: String,
        idempotencyKey: String,
    ): OwnConsentState {
        require(consentType.isNotBlank())
        require(policyVersion.isNotBlank())
        require(idempotencyKey.length >= 16)
        val recorded =
            remote.recordOwnConsent(
                consentType = consentType,
                policyVersion = policyVersion,
                decision = decision,
                language = language,
                evidenceContext = evidenceContext,
                idempotencyKey = idempotencyKey,
            )
        ownConsentByType[recorded.consentType] = recorded
        return recorded
    }

    @Synchronized
    fun ownConsentState(): Map<String, OwnConsentState> = ownConsentByType.toMap()

    @Synchronized
    fun ownConsent(consentType: String): OwnConsentState? = ownConsentByType[consentType]

    @Synchronized
    fun putOwnConsentProjection(state: OwnConsentState) {
        ownConsentByType[state.consentType] = state
    }

    @Synchronized
    fun clearOwnConsentState() {
        ownConsentByType.clear()
    }

    /** Live interaction requires adult declaration and current mandatory acceptance (client-side hint). */
    fun permitsLiveInteractionHint(
        adultEligible: Boolean,
        mandatoryTypes: Set<String> = setOf("TERMS", "PRIVACY", "COMMUNITY_RULES"),
    ): Boolean {
        if (!adultEligible) return false
        return mandatoryTypes.all { type -> ownConsent(type)?.isAccepted == true }
    }
}

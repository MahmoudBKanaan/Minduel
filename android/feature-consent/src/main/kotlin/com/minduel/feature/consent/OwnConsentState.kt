package com.minduel.feature.consent

import java.time.Instant

enum class ConsentDecision {
    ACCEPT,
    WITHDRAW,
}

/**
 * The signed-in account's own effective consent state for a type (safe to cache on device).
 * Does not include other accounts' consents or raw evidence payloads.
 */
data class OwnConsentState(
    val consentType: String,
    val policyVersion: String,
    val decision: ConsentDecision,
    val effectiveAt: Instant,
) {
    init {
        require(consentType.isNotBlank()) { "consentType required" }
        require(policyVersion.isNotBlank()) { "policyVersion required" }
    }

    val isAccepted: Boolean get() = decision == ConsentDecision.ACCEPT
}

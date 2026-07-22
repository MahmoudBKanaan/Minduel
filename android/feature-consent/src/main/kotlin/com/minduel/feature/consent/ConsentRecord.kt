package com.minduel.feature.consent

import java.time.Instant

/** Minimal adult + policy projection retained for live-interaction gating UI. */
data class ConsentRecord(
    val policyVersion: String,
    val acceptedAt: Instant,
    val adultDeclaration: Boolean,
) {
    init {
        require(policyVersion.isNotBlank())
    }

    val permitsLiveInteraction: Boolean get() = adultDeclaration
}

package com.minduel.feature.privacy

import org.junit.Assert.assertFalse
import org.junit.Test

class PrivacyBoundaryTest {
    @Test
    fun `rights commands cannot assert verification or completion`() {
        val fields = SubmitRightsRequestCommand::class.java.declaredFields
            .map { it.name.lowercase() }

        assertFalse(fields.any { "verified" in it || "completed" in it || "legalhold" in it })
    }

    @Test
    fun `privacy dashboard excludes prohibited collection fields`() {
        val fields = PrivacyDashboard::class.java.declaredFields.map { it.name.lowercase() }

        listOf("recording", "audio", "exactlocation", "rawvector", "reportnotes")
            .forEach { prohibited ->
                assertFalse("Privacy dashboard exposes $prohibited", fields.any { prohibited in it })
            }
    }

    @Test(expected = IllegalArgumentException::class)
    fun `dashboard rejects duplicate optional-purpose state`() {
        val state = OptionalConsentState(
            OptionalProcessingPurpose.DIRECT_MARKETING,
            enabled = false,
            policyVersion = "privacy-v2",
        )
        PrivacyDashboard(emptyList(), listOf(state, state), emptyList())
    }
}

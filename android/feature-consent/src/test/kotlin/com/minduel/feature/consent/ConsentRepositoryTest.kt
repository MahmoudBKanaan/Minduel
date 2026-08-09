package com.minduel.feature.consent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ConsentRepositoryTest {
    private val hash = "b".repeat(64)
    private val now = Instant.parse("2026-07-23T12:30:00Z")

    @Test
    fun `caches only public policies and own consent state`() {
        val remote = FakeRemote()
        val repository = ConsentRepository(remote)

        val policies = repository.refreshPublicPolicies("en")
        assertEquals(1, policies.size)
        assertEquals("TERMS", policies.single().type)
        assertEquals(policies, repository.cachedPublicPolicies("en"))

        val own =
            repository.recordOwnConsent(
                consentType = "TERMS",
                policyVersion = "1.0",
                decision = ConsentDecision.ACCEPT,
                language = "en",
                evidenceContext = "onboarding",
                idempotencyKey = "client-consent-key-01",
            )
        assertTrue(own.isAccepted)
        assertEquals(own, repository.ownConsent("TERMS"))
        assertEquals(1, repository.ownConsentState().size)
        // Repository does not expose third-party consent maps — only own state.
        assertTrue(repository.ownConsentState().keys.all { it == "TERMS" })
    }

    @Test
    fun `withdrawal updates own cached state`() {
        val repository = ConsentRepository(FakeRemote())
        repository.recordOwnConsent(
            consentType = "OPTIONAL_ANALYTICS",
            policyVersion = "1.0",
            decision = ConsentDecision.ACCEPT,
            language = "en",
            evidenceContext = "settings",
            idempotencyKey = "client-consent-key-02",
        )
        val withdrawn =
            repository.recordOwnConsent(
                consentType = "OPTIONAL_ANALYTICS",
                policyVersion = "1.0",
                decision = ConsentDecision.WITHDRAW,
                language = "en",
                evidenceContext = "settings",
                idempotencyKey = "client-consent-key-03",
            )
        assertEquals(ConsentDecision.WITHDRAW, withdrawn.decision)
        assertFalse(repository.ownConsent("OPTIONAL_ANALYTICS")!!.isAccepted)
    }

    @Test
    fun `live interaction hint requires adult and mandatory accepts`() {
        val repository = ConsentRepository(FakeRemote())
        assertFalse(repository.permitsLiveInteractionHint(adultEligible = false))
        assertFalse(repository.permitsLiveInteractionHint(adultEligible = true))

        listOf("TERMS", "PRIVACY", "COMMUNITY_RULES").forEach { type ->
            repository.putOwnConsentProjection(
                OwnConsentState(type, "1.0", ConsentDecision.ACCEPT, now),
            )
        }
        assertTrue(repository.permitsLiveInteractionHint(adultEligible = true))
        assertFalse(repository.permitsLiveInteractionHint(adultEligible = false))
    }

    private inner class FakeRemote : ConsentRemoteSource {
        override fun fetchPublicPolicies(language: String): List<PublicPolicyDocument> =
            listOf(
                PublicPolicyDocument(
                    type = "TERMS",
                    version = "1.0",
                    title = "Terms",
                    body = "Public terms body",
                    mandatory = true,
                    publishedAt = now,
                    contentHash = hash,
                    language = language,
                ),
            )

        override fun recordOwnConsent(
            consentType: String,
            policyVersion: String,
            decision: ConsentDecision,
            language: String,
            evidenceContext: String,
            idempotencyKey: String,
        ): OwnConsentState =
            OwnConsentState(
                consentType = consentType,
                policyVersion = policyVersion,
                decision = decision,
                effectiveAt = now,
            )
    }
}

package com.minduel.feature.consent

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PolicyCacheTest {
    private val hash = "a".repeat(64)
    private val now = Instant.parse("2026-07-23T12:00:00Z")

    @Test
    fun `caches public policies per language`() {
        val cache = PolicyCache()
        val en = listOf(policy("TERMS", "en", "Terms EN"))
        val ar = listOf(policy("TERMS", "ar", "Terms AR"))
        cache.replacePublicPolicies("en", en)
        cache.replacePublicPolicies("ar", ar)

        assertEquals("Terms EN", cache.publicPolicies("en").single().title)
        assertEquals("Terms AR", cache.publicPolicies("ar").single().title)
        assertEquals("1.0", cache.activeVersion("en", "TERMS")?.version)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects private material in policy body`() {
        PolicyCache().replacePublicPolicies(
            "en",
            listOf(
                PublicPolicyDocument(
                    type = "TERMS",
                    version = "1.0",
                    title = "Terms",
                    body = "account_id must never appear",
                    mandatory = true,
                    publishedAt = now,
                    contentHash = hash,
                    language = "en",
                ),
            ),
        )
    }

    @Test
    fun `clear removes cached public policies`() {
        val cache = PolicyCache()
        cache.replacePublicPolicies("en", listOf(policy("PRIVACY", "en", "Privacy")))
        cache.clear()
        assertTrue(cache.publicPolicies("en").isEmpty())
        assertNull(cache.activeVersion("en", "PRIVACY"))
    }

    private fun policy(type: String, language: String, title: String) =
        PublicPolicyDocument(
            type = type,
            version = "1.0",
            title = title,
            body = "Public body",
            mandatory = true,
            publishedAt = now,
            contentHash = hash,
            language = language,
        )
}

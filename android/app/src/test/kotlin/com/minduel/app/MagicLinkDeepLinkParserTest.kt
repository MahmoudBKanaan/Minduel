package com.minduel.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MagicLinkDeepLinkParserTest {
    @Test
    fun `accepts only the exact local magic-link callback`() {
        assertEquals("a token", MagicLinkDeepLinkParser.token("https://app.minduel.local/auth/magic-link?token=a%20token"))
        assertNull(MagicLinkDeepLinkParser.token("https://evil.example/auth/magic-link?token=secret"))
        assertNull(MagicLinkDeepLinkParser.token("https://app.minduel.local/auth/magic-link?token=a&next=evil"))
        assertNull(MagicLinkDeepLinkParser.token("https://app.minduel.local/auth/magic-link?token=a#fragment"))
    }
}

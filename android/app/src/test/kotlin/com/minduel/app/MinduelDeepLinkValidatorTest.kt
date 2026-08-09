package com.minduel.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MinduelDeepLinkValidatorTest {
    @Test
    fun `allow-listed local app links resolve to typed routes`() {
        assertEquals(
            MinduelStage.HISTORY,
            MinduelDeepLinkValidator.destination("https://app.minduel.local/app/history"),
        )
    }

    @Test
    fun `untrusted hosts parameters fragments ports and unknown routes are rejected`() {
        listOf(
            "https://evil.example/app/history",
            "https://app.minduel.local/app/history?participant=other",
            "https://app.minduel.local/app/history#item",
            "https://app.minduel.local:8443/app/history",
            "https://user@app.minduel.local/app/history",
            "https://app.minduel.local/app/battle/secret",
            "minduel://app/history",
            "not a URI",
        ).forEach { candidate -> assertNull(candidate, MinduelDeepLinkValidator.destination(candidate)) }
    }
}

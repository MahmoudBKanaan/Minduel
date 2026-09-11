package com.minduel.core.model

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalizedTextPolicyTest {
    @Test fun `mixed Arabic and Latin alias remains valid and isolated`() {
        assertTrue(LocalizedTextPolicy.isAliasValid("سارةSara_7"))
        assertEquals("\u2068سارةSara_7\u2069", LocalizedTextPolicy.isolateAlias("سارةSara_7"))
    }

    @Test fun `bidi overrides are rejected`() {
        assertFalse(LocalizedTextPolicy.isAliasValid("Sara\u202E123"))
    }

    @Test fun `Arabic numerals use the selected locale`() {
        assertEquals("١٢", LocalizedTextPolicy.integer(12, Locale.forLanguageTag("ar")))
    }
}

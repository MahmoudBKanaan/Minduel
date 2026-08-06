package com.minduel.feature.language

import com.minduel.core.model.ContentLanguage
import org.junit.Assert.assertEquals
import org.junit.Test

class LanguageLayoutPolicyTest {
    @Test
    fun arabicIsRtlEnglishIsLtr() {
        assertEquals(ContentDirection.RTL, LanguageLayoutPolicy.direction(ContentLanguage.ARABIC))
        assertEquals(ContentDirection.LTR, LanguageLayoutPolicy.direction(ContentLanguage.ENGLISH))
    }

    @Test
    fun forceArabicRtlIgnoresSelectedLanguage() {
        assertEquals(
            ContentDirection.RTL,
            LanguageLayoutPolicy.direction(ContentLanguage.ENGLISH, forceArabicRtl = true),
        )
    }
}

package com.minduel.core.designsystem.locale

import com.minduel.core.model.ContentLanguage
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ticket 2350 — no unexpected cross-language UI copy in production journeys. */
class LanguageJourneyGuardTest {
    @Test
    fun arabicAllowsBrandButRejectsEnglishUiCopy() {
        assertTrue(
            LanguageJourneyGuard.isJourneyLanguagePure(
                ContentLanguage.ARABIC,
                "مرحبا بك في Minduel — WebRTC",
            ),
        )
        val leaks =
            LanguageJourneyGuard.unexpectedTokens(
                ContentLanguage.ARABIC,
                "Please continue to assessment",
            )
        assertTrue(leaks.isNotEmpty())
        assertFalse(
            LanguageJourneyGuard.isJourneyLanguagePure(
                ContentLanguage.ARABIC,
                "Please continue to assessment",
            ),
        )
    }

    @Test
    fun englishRejectsArabicScript() {
        assertTrue(
            LanguageJourneyGuard.isJourneyLanguagePure(
                ContentLanguage.ENGLISH,
                "Welcome to Minduel battle",
            ),
        )
        assertFalse(
            LanguageJourneyGuard.isJourneyLanguagePure(
                ContentLanguage.ENGLISH,
                "Welcome مرحبا",
            ),
        )
    }

    @Test
    fun approvedTechnicalTokensListed() {
        assertTrue(LanguageJourneyGuard.ApprovedCrossLanguageTokens.contains("Minduel"))
        assertTrue(LanguageJourneyGuard.ApprovedCrossLanguageTokens.contains("LiveKit"))
    }
}

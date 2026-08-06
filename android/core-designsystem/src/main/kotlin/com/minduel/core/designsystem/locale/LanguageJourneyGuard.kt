package com.minduel.core.designsystem.locale

import com.minduel.core.model.ContentLanguage

/**
 * Production journey language purity (ticket 2350 / KB D-004 / §34).
 *
 * Arabic journeys must not surface unexpected English UI copy.
 * English journeys must not surface unexpected Arabic UI copy.
 * Approved exceptions: brand/technical tokens (Minduel, LiveKit, WebRTC, UUID patterns, etc.).
 */
public object LanguageJourneyGuard {
    /** Approved brand / technical tokens allowed in either language. */
    public val ApprovedCrossLanguageTokens: Set<String> =
        setOf(
            "Minduel",
            "LiveKit",
            "WebRTC",
            "WebSocket",
            "TURN",
            "STUN",
            "FCM",
            "OAuth",
            "OIDC",
            "JWT",
            "API",
            "UTC",
            "HTTPS",
            "HTTP",
            "PDF",
            "JSON",
            "ID",
            "UUID",
            "EN",
            "AR",
            "SSO",
            "MFA",
        )

    private val arabicChar = Regex("[\\u0600-\\u06FF]")
    private val latinWord = Regex("\\b[A-Za-z]{2,}\\b")

    public fun containsArabicScript(text: String): Boolean = arabicChar.containsMatchIn(text)

    public fun latinWords(text: String): List<String> =
        latinWord.findAll(text).map { it.value }.toList()

    /**
     * Returns unexpected foreign tokens for a journey language, excluding approved brand/technical names.
     */
    public fun unexpectedTokens(language: ContentLanguage, visibleText: String): List<String> {
        val exceptions = ApprovedCrossLanguageTokens.map { it.lowercase() }.toSet()
        return when (language) {
            ContentLanguage.ARABIC ->
                latinWords(visibleText)
                    .filterNot { word ->
                        exceptions.contains(word.lowercase()) ||
                            word.all { it.isDigit() } ||
                            looksLikeTechnicalId(word)
                    }
            ContentLanguage.ENGLISH ->
                if (containsArabicScript(visibleText)) {
                    listOf("<arabic-script>")
                } else {
                    emptyList()
                }
        }
    }

    public fun isJourneyLanguagePure(language: ContentLanguage, visibleText: String): Boolean =
        unexpectedTokens(language, visibleText).isEmpty()

    private fun looksLikeTechnicalId(word: String): Boolean {
        if (word.length >= 8 && word.any { it.isDigit() } && word.any { it.isLetter() }) {
            return true
        }
        // Short protocol codes / versions
        return word.matches(Regex("v\\d+", RegexOption.IGNORE_CASE)) ||
            word.matches(Regex("S-\\d{2}"))
    }
}

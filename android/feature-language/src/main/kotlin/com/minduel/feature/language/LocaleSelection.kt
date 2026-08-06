package com.minduel.feature.language

import com.minduel.core.model.ContentLanguage
import java.util.Locale

/**
 * Explicit application locale selection (ticket 2325 / KB D-004).
 *
 * Only [ContentLanguage.ENGLISH] (`en`) and [ContentLanguage.ARABIC] (`ar`) are valid.
 * Free-form device locales (e.g. `en-US`, `ar-SA`) must never select battle or content language.
 */
object LocaleSelection {
    /**
     * Parse an explicit user/app selection. Rejects regional BCP-47 tags and unsupported values.
     */
    fun parseExplicit(raw: String): ContentLanguage {
        require(raw.isNotBlank()) { "language is required" }
        val trimmed = raw.trim()
        require('-' !in trimmed && '_' !in trimmed) {
            "regional locale tags are not supported; use en or ar"
        }
        return ContentLanguage.fromWireName(trimmed.lowercase(Locale.ROOT))
    }

    fun tryParseExplicit(raw: String?): ContentLanguage? =
        runCatching { parseExplicit(requireNotNull(raw)) }.getOrNull()

    /**
     * Device locale is never used to choose battle/content language.
     * Callers must pass an explicit stored preference instead.
     */
    @Suppress("UNUSED_PARAMETER", "FunctionOnlyReturningConstant")
    fun fromDeviceLocale(deviceLocale: Locale): ContentLanguage? = null

    @Suppress("UNUSED_PARAMETER", "FunctionOnlyReturningConstant")
    fun fromDeviceLocaleTag(deviceLocaleTag: String?): ContentLanguage? = null

    fun requiresRtl(language: ContentLanguage): Boolean = language == ContentLanguage.ARABIC

    fun layoutDirection(language: ContentLanguage): ContentDirection =
        LanguageLayoutPolicy.direction(language)
}

package com.minduel.feature.language

import com.minduel.core.model.ContentLanguage

enum class ContentDirection {
    LTR,
    RTL,
}

/**
 * Layout direction from explicit content language only (not device locale).
 * Ticket 2324 pairs with the `rtlTest` flavour that forces Arabic RTL for QA.
 */
object LanguageLayoutPolicy {
    fun direction(value: ContentLanguage): ContentDirection =
        if (value == ContentLanguage.ARABIC) ContentDirection.RTL else ContentDirection.LTR

    /**
     * When [forceArabicRtl] is true (rtlTest build), always RTL regardless of device locale.
     */
    fun direction(value: ContentLanguage, forceArabicRtl: Boolean): ContentDirection {
        if (forceArabicRtl) {
            return ContentDirection.RTL
        }
        return direction(value)
    }
}

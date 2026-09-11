package com.minduel.feature.language

/**
 * RTL test build contract (ticket 2324 / KB §34).
 *
 * The `rtlTest` product flavour sets [FORCE_ARABIC_RTL] so layout direction is Arabic RTL
 * regardless of the device system locale. Production and academic flavours leave this false.
 */
object RtlTestBuild {
    /**
     * Overridden by flavour-specific source set (`src/rtlTest/...`) when the rtlTest flavour is selected.
     * Default (production/academic) is false.
     */
    @JvmField
    var FORCE_ARABIC_RTL: Boolean = DefaultRtlForce.VALUE

    fun isRtlTestBuild(): Boolean = FORCE_ARABIC_RTL

    fun effectiveContentLanguage(selected: com.minduel.core.model.ContentLanguage):
        com.minduel.core.model.ContentLanguage =
        if (FORCE_ARABIC_RTL) {
            com.minduel.core.model.ContentLanguage.ARABIC
        } else {
            selected
        }
}

/**
 * Default force flag; `src/rtlTest` replaces this with true via [RtlTestBuildInitializer].
 */
internal object DefaultRtlForce {
    const val VALUE: Boolean = false
}

package com.minduel.app

import android.app.Application
import android.content.res.Configuration
import com.minduel.core.model.ContentLanguage
import com.minduel.feature.language.RtlTestBuild
import dagger.hilt.android.HiltAndroidApp
import java.util.Locale

@HiltAndroidApp
class MinduelApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Ticket 2324: rtlTest flavour forces Arabic RTL irrespective of device locale.
        if (resources.getBoolean(R.bool.force_arabic_rtl) || isForceArabicRtlFromBuildConfig()) {
            RtlTestBuild.FORCE_ARABIC_RTL = true
            applyForcedArabicConfiguration()
        }
    }

    private fun isForceArabicRtlFromBuildConfig(): Boolean =
        runCatching {
            val field = Class.forName("com.minduel.app.BuildConfig").getField("FORCE_ARABIC_RTL")
            field.getBoolean(null)
        }.getOrDefault(false)

    private fun applyForcedArabicConfiguration() {
        val locale = Locale.forLanguageTag(ContentLanguage.ARABIC.wireName)
        Locale.setDefault(locale)
        val config = Configuration(resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        @Suppress("DEPRECATION")
        resources.updateConfiguration(config, resources.displayMetrics)
    }
}


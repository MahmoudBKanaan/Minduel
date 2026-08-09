package com.minduel.feature.settings

enum class SupportedLanguage(
    val tag: String,
    val usesRtl: Boolean,
) {
    ENGLISH("en", false),
    ARABIC("ar", true),
    ;

    companion object {
        /**
         * Explicit selection only (ticket 2325). Rejects `en-US`, `ar-SA`, and other tags.
         */
        fun parseExplicit(raw: String): SupportedLanguage {
            val trimmed = raw.trim()
            require('-' !in trimmed && '_' !in trimmed) {
                "Unsupported language: use en or ar"
            }
            return entries.singleOrNull { it.tag.equals(trimmed, ignoreCase = true) }
                ?: throw IllegalArgumentException("Unsupported language: use en or ar")
        }

        /** Never infer settings language from the device locale. */
        @Suppress("UNUSED_PARAMETER", "FunctionOnlyReturningConstant")
        fun fromDeviceLocaleTag(tag: String?): SupportedLanguage? = null
    }
}

enum class NotificationCategory {
    MATCH,
    ACCOUNT,
    MODERATION,
    OPERATIONAL,
}

data class NotificationSettings(
    val enabledCategories: Set<NotificationCategory>,
    val showSensitivePreview: Boolean = false,
) {
    init {
        require(!showSensitivePreview) {
            "Sensitive notification previews are prohibited"
        }
    }
}

data class AccessibilitySettings(
    val reduceMotion: Boolean,
    val textScale: Float,
    val talkBackOptimisedNavigation: Boolean,
) {
    init {
        require(textScale in MIN_TEXT_SCALE..MAX_TEXT_SCALE)
    }

    companion object {
        const val MIN_TEXT_SCALE = 1.0f
        const val MAX_TEXT_SCALE = 2.0f
    }
}

enum class PreferredAudioRoute {
    SYSTEM_DEFAULT,
    EARPIECE,
    SPEAKER,
    BLUETOOTH,
}

data class AudioSettings(
    val preferredRoute: PreferredAudioRoute,
    val microphoneEnabledByDefault: Boolean = false,
) {
    init {
        require(!microphoneEnabledByDefault) {
            "Microphone activation requires an explicit live-interaction action"
        }
    }
}

data class UserSettings(
    val language: SupportedLanguage,
    val notifications: NotificationSettings,
    val accessibility: AccessibilitySettings,
    val audio: AudioSettings,
)

data class UpdateSettingsCommand(
    val settings: UserSettings,
    val clientCommandId: String,
) {
    init {
        require(clientCommandId.isNotBlank())
    }
}

enum class AccountSettingsDestination {
    PROFILE,
    PRIVACY_AND_DATA,
    SESSION_SECURITY,
    DELETE_ACCOUNT,
}

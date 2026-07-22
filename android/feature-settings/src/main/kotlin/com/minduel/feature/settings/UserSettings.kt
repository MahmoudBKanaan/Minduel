package com.minduel.feature.settings

enum class SupportedLanguage(val tag: String, val usesRtl: Boolean) {
    ENGLISH("en", false),
    ARABIC("ar", true),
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

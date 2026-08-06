package com.minduel.core.designsystem.a11y

import com.minduel.core.model.ContentLanguage

/**
 * KB §8.5 screen catalogue S-01..S-27 for accessibility scanning (ticket 2344).
 */
public enum class MinduelScreen(
    public val id: String,
    public val titleEn: String,
) {
    S01("S-01", "Splash / maintenance / required update"),
    S02("S-02", "Language"),
    S03("S-03", "Onboarding and safety"),
    S04("S-04", "Authentication"),
    S05("S-05", "Terms and consent"),
    S06("S-06", "Alias and avatar"),
    S07("S-07", "Assessment introduction"),
    S08("S-08", "Assessment item"),
    S09("S-09", "Assessment result"),
    S10("S-10", "Home canvas"),
    S11("S-11", "Home list/search"),
    S12("S-12", "Competition detail"),
    S13("S-13", "Competition waiting"),
    S14("S-14", "Random match setup"),
    S15("S-15", "Match found / acceptance"),
    S16("S-16", "Connection progress"),
    S17("S-17", "Competition negotiation"),
    S18("S-18", "Battle round"),
    S19("S-19", "Connection recovery"),
    S20("S-20", "Battle result"),
    S21("S-21", "Profile"),
    S22("S-22", "History"),
    S23("S-23", "Report and block"),
    S24("S-24", "Privacy and data"),
    S25("S-25", "Session security"),
    S26("S-26", "Settings"),
    S27("S-27", "Appeal"),
    ;

    public companion object {
        public val allIds: List<String> = entries.map { it.id }

        public fun requireCompleteCatalogue(): Boolean = entries.size == 27
    }
}

public data class ScreenA11yExpectation(
    val screen: MinduelScreen,
    val language: ContentLanguage,
    /** Required semantics / content-description keys for the screen. */
    val requiredSemanticKeys: Set<String>,
    val mustNotExposeHiddenStrikes: Boolean = true,
)

/**
 * Baseline Compose semantics / scanner expectations per screen and language.
 */
public object ScreenA11yCatalogue {
    public fun expectations(language: ContentLanguage): List<ScreenA11yExpectation> =
        MinduelScreen.entries.map { screen ->
            ScreenA11yExpectation(
                screen = screen,
                language = language,
                requiredSemanticKeys = baseKeys(screen),
                mustNotExposeHiddenStrikes = true,
            )
        }

    public fun allLanguageExpectations(): List<ScreenA11yExpectation> =
        ContentLanguage.entries.flatMap { expectations(it) }

    @Suppress("CyclomaticComplexMethod") // The screen catalogue is intentionally an exhaustive enum-to-requirements map.
    private fun baseKeys(screen: MinduelScreen): Set<String> {
        val common = setOf("cd_back", "label_loading")
        return when (screen) {
            MinduelScreen.S01 -> common + "app_name"
            MinduelScreen.S02 -> setOf("label_language_english", "label_language_arabic")
            MinduelScreen.S03 -> setOf("label_adult_only", "label_peer_scoring", "label_no_recording")
            MinduelScreen.S04 -> setOf("action_continue", "cd_close")
            MinduelScreen.S05 -> setOf("action_continue", "action_cancel")
            MinduelScreen.S06 -> setOf("action_save", "cd_profile")
            MinduelScreen.S07 -> setOf("assessment_title", "action_continue")
            MinduelScreen.S08 -> setOf("assessment_progress", "action_next", "action_previous")
            MinduelScreen.S09 -> setOf("assessment_title", "action_done")
            MinduelScreen.S10 -> setOf("nav_home", "a11y_discovery_list")
            MinduelScreen.S11 -> setOf("cd_search", "a11y_discovery_list", "a11y_discovery_item")
            MinduelScreen.S12 -> setOf("competition_canvas_title", "action_join_queue")
            MinduelScreen.S13 -> setOf("action_leave_queue", "label_loading")
            MinduelScreen.S14 -> setOf("action_join_queue", "cd_settings")
            MinduelScreen.S15 -> setOf("a11y_match_found", "action_accept", "action_decline")
            MinduelScreen.S16 -> setOf("label_loading", "action_retry")
            MinduelScreen.S17 -> setOf("action_continue", "cd_close")
            MinduelScreen.S18 ->
                setOf(
                    "battle_round_label",
                    "a11y_score_value",
                    "a11y_timer_value",
                    "a11y_question_prompt",
                    "action_fair",
                    "action_unfair",
                    "cd_mute",
                    "cd_leave_battle",
                    "cd_report",
                    "cd_block",
                )
            MinduelScreen.S19 -> setOf("a11y_reconnect_countdown", "action_retry", "cd_leave_battle")
            MinduelScreen.S20 ->
                setOf(
                    "result_title",
                    "a11y_battle_result",
                    "result_win",
                    "result_loss",
                    "result_tie",
                )
            MinduelScreen.S21 -> setOf("nav_profile", "action_save")
            MinduelScreen.S22 -> setOf("nav_history")
            MinduelScreen.S23 -> setOf("cd_report", "cd_block", "action_submit")
            MinduelScreen.S24 -> setOf("nav_privacy", "action_continue")
            MinduelScreen.S25 -> setOf("cd_settings", "action_done")
            MinduelScreen.S26 -> setOf("cd_settings", "label_language_english", "label_language_arabic")
            MinduelScreen.S27 -> setOf("action_submit", "action_cancel")
        }
    }

    /** Forbidden tokens in live-screen semantics (hidden strikes until result page details). */
    public fun forbiddenLiveTokens(): Set<String> =
        LiveEventAnnouncer.forbiddenPayloadTokens() + setOf("strike_total_live")
}

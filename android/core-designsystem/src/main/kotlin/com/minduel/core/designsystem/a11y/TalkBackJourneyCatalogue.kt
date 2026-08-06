package com.minduel.core.designsystem.a11y

import com.minduel.core.model.ContentLanguage

/**
 * TalkBack journey scripts (ticket 2348 / KB §34 / §8).
 * Journeys: first run, assessment, queue, battle, report/block, privacy, deletion.
 */
public enum class TalkBackJourney(public val id: String) {
    FIRST_RUN("first_run"),
    ASSESSMENT("assessment"),
    QUEUE("queue"),
    BATTLE("battle"),
    REPORT_BLOCK("report_block"),
    PRIVACY("privacy"),
    DELETION("deletion"),
}

public data class TalkBackStep(
    val screen: MinduelScreen,
    val announcementKeys: List<String>,
    val focusTargetKeys: List<String>,
    val mustNotAnnounce: Set<String> = LiveEventAnnouncer.forbiddenPayloadTokens(),
)

public object TalkBackJourneyCatalogue {
    public fun steps(journey: TalkBackJourney): List<TalkBackStep> =
        when (journey) {
            TalkBackJourney.FIRST_RUN -> firstRunSteps()
            TalkBackJourney.ASSESSMENT -> assessmentSteps()
            TalkBackJourney.QUEUE -> queueSteps()
            TalkBackJourney.BATTLE -> battleSteps()
            TalkBackJourney.REPORT_BLOCK -> reportBlockSteps()
            TalkBackJourney.PRIVACY -> privacySteps()
            TalkBackJourney.DELETION -> deletionSteps()
        }

    private fun firstRunSteps(): List<TalkBackStep> =
        listOf(
            TalkBackStep(MinduelScreen.S01, listOf("app_name"), listOf("action_continue")),
            TalkBackStep(
                MinduelScreen.S02,
                listOf("label_language_english", "label_language_arabic"),
                listOf("label_language_english"),
            ),
            TalkBackStep(
                MinduelScreen.S03,
                listOf("label_adult_only", "label_peer_scoring", "label_no_recording"),
                listOf("action_continue"),
            ),
            TalkBackStep(MinduelScreen.S04, listOf("action_continue"), listOf("action_continue")),
            TalkBackStep(MinduelScreen.S05, listOf("action_continue"), listOf("action_continue")),
            TalkBackStep(MinduelScreen.S06, listOf("cd_profile"), listOf("action_save")),
        )

    private fun assessmentSteps(): List<TalkBackStep> =
        listOf(
            TalkBackStep(MinduelScreen.S07, listOf("assessment_title"), listOf("action_continue")),
            TalkBackStep(
                MinduelScreen.S08,
                listOf("assessment_progress", "a11y_question_prompt"),
                listOf("action_next"),
            ),
            TalkBackStep(MinduelScreen.S09, listOf("assessment_title"), listOf("action_done")),
        )

    private fun queueSteps(): List<TalkBackStep> =
        listOf(
            TalkBackStep(MinduelScreen.S14, listOf("action_join_queue"), listOf("action_join_queue")),
            TalkBackStep(MinduelScreen.S13, listOf("label_loading"), listOf("action_leave_queue")),
            TalkBackStep(
                MinduelScreen.S15,
                listOf("a11y_match_found"),
                listOf("action_accept", "action_decline"),
            ),
        )

    private fun battleSteps(): List<TalkBackStep> =
        listOf(
            TalkBackStep(MinduelScreen.S16, listOf("label_loading"), listOf("action_retry")),
            TalkBackStep(
                MinduelScreen.S18,
                listOf(
                    "a11y_round_transition",
                    "a11y_score_value",
                    "a11y_timer_value",
                    "a11y_score_reveal",
                ),
                listOf("cd_mute", "cd_leave_battle", "cd_report", "cd_block"),
            ),
            TalkBackStep(
                MinduelScreen.S19,
                listOf("a11y_reconnect_countdown"),
                listOf("action_retry", "cd_leave_battle"),
            ),
            TalkBackStep(
                MinduelScreen.S20,
                listOf("a11y_battle_result", "result_title"),
                listOf("action_done"),
            ),
        )

    private fun reportBlockSteps(): List<TalkBackStep> =
        listOf(
            TalkBackStep(
                MinduelScreen.S23,
                listOf("cd_report", "cd_block"),
                listOf("action_submit", "cd_block"),
            ),
        )

    private fun privacySteps(): List<TalkBackStep> =
        listOf(TalkBackStep(MinduelScreen.S24, listOf("nav_privacy"), listOf("action_continue")))

    private fun deletionSteps(): List<TalkBackStep> =
        listOf(
            TalkBackStep(
                MinduelScreen.S24,
                listOf("nav_privacy"),
                listOf("action_continue", "action_submit"),
            ),
        )

    public fun allJourneysBothLanguages(): List<Pair<TalkBackJourney, ContentLanguage>> =
        TalkBackJourney.entries.flatMap { j ->
            ContentLanguage.entries.map { lang -> j to lang }
        }

    public fun assertNoHiddenStrikeLeak(step: TalkBackStep): Boolean {
        val banned = step.mustNotAnnounce
        val blob = (step.announcementKeys + step.focusTargetKeys).joinToString(" ").lowercase()
        return banned.none { blob.contains(it) }
    }
}

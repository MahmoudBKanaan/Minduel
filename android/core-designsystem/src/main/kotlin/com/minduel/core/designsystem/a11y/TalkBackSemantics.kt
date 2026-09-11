package com.minduel.core.designsystem.a11y

/**
 * TalkBack / accessibility semantics catalogue for live interaction (ticket 2334 / KB §34).
 * Every live control, score, timer, question, state transition and safety action has a stable key
 * mapped to localised strings (see strings.xml).
 */
public enum class LiveControlSemantic(public val stringName: String) {
    MUTE("cd_mute"),
    UNMUTE("cd_unmute"),
    LEAVE_BATTLE("cd_leave_battle"),
    REPORT("cd_report"),
    BLOCK("cd_block"),
    FAIR("action_fair"),
    UNFAIR("action_unfair"),
    SUBMIT_SCORE("action_submit"),
    ACCEPT_MATCH("action_accept"),
    DECLINE_MATCH("action_decline"),
}

public enum class BattleValueSemantic(public val stringName: String) {
    SCORE_VALUE("a11y_score_value"),
    TIMER_VALUE("a11y_timer_value"),
    QUESTION_PROMPT("a11y_question_prompt"),
    ROUND_STATE("a11y_round_state"),
    PHASE_TRANSITION("a11y_phase_transition"),
    OPPONENT_TURN("a11y_opponent_turn"),
    YOUR_TURN("a11y_your_turn"),
}

public enum class SafetyActionSemantic(public val stringName: String) {
    REPORT("cd_report"),
    BLOCK("cd_block"),
    LEAVE("cd_leave_battle"),
    MUTE("cd_mute"),
}

/**
 * Builds TalkBack content descriptions from templates. UI layers resolve [stringName] via resources.
 */
public object TalkBackSemantics {
    public data class Announcement(
        public val key: String,
        public val args: List<String> = emptyList(),
        public val liveRegion: Boolean = false,
    )

    public fun forControl(control: LiveControlSemantic): Announcement =
        Announcement(key = control.stringName)

    public fun forScore(score: Int, max: Int = 10): Announcement =
        Announcement(key = BattleValueSemantic.SCORE_VALUE.stringName, args = listOf(score.toString(), max.toString()))

    public fun forTimer(remainingSeconds: Int): Announcement =
        Announcement(
            key = BattleValueSemantic.TIMER_VALUE.stringName,
            args = listOf(remainingSeconds.toString()),
            liveRegion = true,
        )

    public fun forQuestion(round: Int, total: Int, promptSummary: String): Announcement =
        Announcement(
            key = BattleValueSemantic.QUESTION_PROMPT.stringName,
            args = listOf(round.toString(), total.toString(), promptSummary),
        )

    public fun forStateTransition(fromPhase: String, toPhase: String): Announcement =
        Announcement(
            key = BattleValueSemantic.PHASE_TRANSITION.stringName,
            args = listOf(fromPhase, toPhase),
            liveRegion = true,
        )

    public fun forSafety(action: SafetyActionSemantic): Announcement =
        Announcement(key = action.stringName)

    /** Complete set required by ticket 2334 for contract tests. */
    public fun requiredSemanticKeys(): Set<String> =
        LiveControlSemantic.entries.map { it.stringName }.toSet() +
            BattleValueSemantic.entries.map { it.stringName }.toSet() +
            SafetyActionSemantic.entries.map { it.stringName }.toSet()
}

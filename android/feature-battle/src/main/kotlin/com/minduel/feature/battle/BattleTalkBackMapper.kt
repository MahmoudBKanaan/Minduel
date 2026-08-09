package com.minduel.feature.battle

import com.minduel.core.designsystem.a11y.BattleValueSemantic
import com.minduel.core.designsystem.a11y.LiveControlSemantic
import com.minduel.core.designsystem.a11y.SafetyActionSemantic
import com.minduel.core.designsystem.a11y.TalkBackSemantics

/**
 * Maps battle projection and commands to TalkBack announcements (ticket 2334).
 */
public object BattleTalkBackMapper {
    public fun controlsForPhase(phase: BattlePhase): List<LiveControlSemantic> =
        when (phase) {
            BattlePhase.CONNECTING -> listOf(LiveControlSemantic.LEAVE_BATTLE)
            BattlePhase.ACTIVE ->
                listOf(
                    LiveControlSemantic.MUTE,
                    LiveControlSemantic.UNMUTE,
                    LiveControlSemantic.FAIR,
                    LiveControlSemantic.UNFAIR,
                    LiveControlSemantic.SUBMIT_SCORE,
                    LiveControlSemantic.LEAVE_BATTLE,
                    LiveControlSemantic.REPORT,
                    LiveControlSemantic.BLOCK,
                )
            BattlePhase.RESULT -> listOf(LiveControlSemantic.LEAVE_BATTLE, LiveControlSemantic.REPORT)
            BattlePhase.TERMINATED -> listOf(LiveControlSemantic.LEAVE_BATTLE)
        }

    public fun announceProjection(projection: BattleProjection): TalkBackSemantics.Announcement =
        TalkBackSemantics.Announcement(
            key = BattleValueSemantic.ROUND_STATE.stringName,
            args =
                listOf(
                    projection.phase.name,
                    projection.roundNumber.toString(),
                    projection.totalRounds.toString(),
                ),
            liveRegion = true,
        )

    public fun announceScore(score: Int): TalkBackSemantics.Announcement = TalkBackSemantics.forScore(score)

    public fun announceCommand(type: BattleCommand.Type): TalkBackSemantics.Announcement =
        when (type) {
            BattleCommand.Type.MUTE -> TalkBackSemantics.forControl(LiveControlSemantic.MUTE)
            BattleCommand.Type.LEAVE -> TalkBackSemantics.forSafety(SafetyActionSemantic.LEAVE)
            BattleCommand.Type.REPORT -> TalkBackSemantics.forSafety(SafetyActionSemantic.REPORT)
            BattleCommand.Type.BLOCK -> TalkBackSemantics.forSafety(SafetyActionSemantic.BLOCK)
            BattleCommand.Type.MARK_FAIR -> TalkBackSemantics.forControl(LiveControlSemantic.FAIR)
            BattleCommand.Type.MARK_UNFAIR -> TalkBackSemantics.forControl(LiveControlSemantic.UNFAIR)
            BattleCommand.Type.SCORE_OPPONENT -> TalkBackSemantics.forControl(LiveControlSemantic.SUBMIT_SCORE)
        }

    public fun announcePhaseChange(
        from: BattlePhase,
        to: BattlePhase,
    ): TalkBackSemantics.Announcement = TalkBackSemantics.forStateTransition(from.name, to.name)
}

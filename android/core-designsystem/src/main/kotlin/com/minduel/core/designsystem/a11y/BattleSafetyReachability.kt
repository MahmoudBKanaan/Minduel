package com.minduel.core.designsystem.a11y

/**
 * Battle safety controls must stay reachable within two actions at maximum font/display scaling
 * (ticket 2349 / KB §8.6 / §15.2).
 *
 * Action budget:
 *  0 = already focused / visible on primary battle chrome
 *  1 = one focus/tab or one open-overflow
 *  2 = open overflow + activate control
 */
public object BattleSafetyReachability {
    public enum class SafetyControl {
        MUTE,
        LEAVE,
        REPORT,
        BLOCK,
    }

    public data class Reachability(
        val control: SafetyControl,
        val actionsRequired: Int,
        val path: List<String>,
    ) {
        init {
            require(actionsRequired in 0..2) { "safety controls must be within two actions" }
            require(path.isNotEmpty())
        }
    }

    /**
     * At any supported font scale (including maximum 2.0), primary safety actions remain on the
     * battle chrome (0–1 actions). Secondary block may sit behind a single overflow (2 actions).
     */
    public fun plan(fontScale: Float): List<Reachability> {
        require(FontScaleLayoutPolicy.isSupportedFontScale(fontScale))
        val atMax = fontScale >= FontScaleLayoutPolicy.MAX_FONT_SCALE - 1e-3f
        return listOf(
            Reachability(
                SafetyControl.MUTE,
                actionsRequired = 0,
                path = listOf("battle_chrome", "mute"),
            ),
            Reachability(
                SafetyControl.LEAVE,
                actionsRequired = 0,
                path = listOf("battle_chrome", "leave"),
            ),
            Reachability(
                SafetyControl.REPORT,
                actionsRequired = if (atMax) 1 else 0,
                path =
                    if (atMax) {
                        listOf("battle_chrome", "safety_overflow", "report")
                    } else {
                        listOf("battle_chrome", "report")
                    },
            ),
            Reachability(
                SafetyControl.BLOCK,
                actionsRequired = if (atMax) 2 else 1,
                path =
                    if (atMax) {
                        listOf("battle_chrome", "safety_overflow", "block")
                    } else {
                        listOf("battle_chrome", "more_safety", "block")
                    },
            ),
        )
    }

    public fun allWithinTwoActions(fontScale: Float): Boolean =
        plan(fontScale).all { it.actionsRequired <= 2 }

    public fun maxActionsRequired(fontScale: Float): Int =
        plan(fontScale).maxOf { it.actionsRequired }
}

package com.minduel.core.designsystem.a11y

import com.minduel.core.model.ContentLanguage

/**
 * Logical focus / reading order for LTR English and RTL Arabic (ticket 2337 / KB §34).
 * Focus follows reading and action order, not raw visual left-to-right in RTL.
 */
public object FocusOrderPolicy {
    public enum class ReadingDirection {
        LTR,
        RTL,
    }

    public fun readingDirection(language: ContentLanguage): ReadingDirection =
        when (language) {
            ContentLanguage.ENGLISH -> ReadingDirection.LTR
            ContentLanguage.ARABIC -> ReadingDirection.RTL
        }

    /**
     * Orders focusable action ids for a screen. [primaryActions] come first (e.g. Continue),
     * then [contentItems] in reading order, then [secondaryActions] (e.g. Cancel / safety).
     */
    public fun orderedFocusIds(
        language: ContentLanguage,
        primaryActions: List<String>,
        contentItems: List<String>,
        secondaryActions: List<String> = emptyList(),
    ): List<String> {
        val content =
            if (readingDirection(language) == ReadingDirection.RTL) {
                // Content already authored in logical start→end order; do not reverse ids by visual x.
                contentItems
            } else {
                contentItems
            }
        return primaryActions + content + secondaryActions
    }

    /**
     * Validates that a proposed traversal matches logical order (no random jumps).
     */
    public fun isLogicalOrder(expected: List<String>, actual: List<String>): Boolean =
        expected == actual

    /** Battle live chrome: mute → score → fair/unfair → leave → report/block. */
    public fun battleLiveControlOrder(): List<String> =
        listOf(
            "mute",
            "submit_score",
            "fair",
            "unfair",
            "leave",
            "report",
            "block",
        )

    /** Admin shell: skip-link → topbar → nav → main → dialog. */
    public fun adminShellOrder(): List<String> =
        listOf("skip_to_main", "topbar", "nav", "main", "dialog")
}

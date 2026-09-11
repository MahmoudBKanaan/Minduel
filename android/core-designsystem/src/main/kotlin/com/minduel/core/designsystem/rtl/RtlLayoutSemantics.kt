package com.minduel.core.designsystem.rtl

import androidx.compose.ui.unit.LayoutDirection
import com.minduel.core.model.ContentLanguage

/**
 * RTL-aware navigation and directional icons (ticket 2332).
 * Logical score, media and timeline semantics stay order-invariant.
 */
public object RtlLayoutSemantics {
    public fun layoutDirection(language: ContentLanguage): LayoutDirection =
        when (language) {
            ContentLanguage.ARABIC -> LayoutDirection.Rtl
            ContentLanguage.ENGLISH -> LayoutDirection.Ltr
        }

    /**
     * Mirrors a horizontal navigation/chevron affordance in RTL.
     * Returns true when the visual asset should be horizontally flipped.
     */
    public fun mirrorDirectionalIcon(
        language: ContentLanguage,
        icon: DirectionalIconKind,
    ): Boolean {
        if (layoutDirection(language) != LayoutDirection.Rtl) {
            return false
        }
        return when (icon) {
            DirectionalIconKind.BACK,
            DirectionalIconKind.FORWARD,
            DirectionalIconKind.CHEVRON_NEXT,
            DirectionalIconKind.CHEVRON_PREVIOUS,
            DirectionalIconKind.REPLY_ARROW,
            -> true
            // Physical / media direction that must not flip (timeline still logical progression)
            DirectionalIconKind.MEDIA_PLAY,
            DirectionalIconKind.VOLUME,
            DirectionalIconKind.TIMELINE_PLAYHEAD,
            -> false
        }
    }

    /**
     * Score values and peer-score order remain logical (own vs opponent), not visual left/right.
     */
    public fun scoreLane(own: Boolean): LogicalLane =
        if (own) LogicalLane.PRIMARY else LogicalLane.SECONDARY

    /**
     * Timeline progression is always logical sequence; event sequence is server order.
     */
    public fun timelineProgression(): TimelineSemantics = TimelineSemantics.LOGICAL_SEQUENCE
}

public enum class DirectionalIconKind {
    BACK,
    FORWARD,
    CHEVRON_NEXT,
    CHEVRON_PREVIOUS,
    REPLY_ARROW,
    MEDIA_PLAY,
    VOLUME,
    TIMELINE_PLAYHEAD,
}

/** Logical lanes independent of physical left/right. */
public enum class LogicalLane {
    PRIMARY,
    SECONDARY,
}

public enum class TimelineSemantics {
    /** Events ordered by server sequence / time — not flipped in RTL. */
    LOGICAL_SEQUENCE,
}

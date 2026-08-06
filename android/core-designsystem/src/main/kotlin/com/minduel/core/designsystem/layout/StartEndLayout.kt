package com.minduel.core.designsystem.layout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * Prefer start/end over left/right for layout semantics (ticket 2333 / KB §34).
 * Physical left/right is only for intentional absolute direction (e.g. media waveform).
 */
public object StartEndLayout {
    public fun padding(
        start: Dp = 0.dp,
        top: Dp = 0.dp,
        end: Dp = 0.dp,
        bottom: Dp = 0.dp,
    ): PaddingValues = PaddingValues(start = start, top = top, end = end, bottom = bottom)

    public fun horizontalArrangement(layoutDirection: LayoutDirection): Arrangement.Horizontal =
        if (layoutDirection == LayoutDirection.Rtl) {
            Arrangement.Start
        } else {
            Arrangement.Start
        }

    public fun alignmentStart(): Alignment.Horizontal = Alignment.Start

    public fun alignmentEnd(): Alignment.Horizontal = Alignment.End

    /**
     * Maps a physical side only when the caller intentionally requires absolute direction
     * (media scrubber, map, etc.). UI chrome must use [Edge.START] / [Edge.END].
     */
    public fun resolvePhysical(
        edge: Edge,
        layoutDirection: LayoutDirection,
    ): PhysicalSide =
        when (edge) {
            Edge.START ->
                if (layoutDirection == LayoutDirection.Rtl) PhysicalSide.RIGHT else PhysicalSide.LEFT
            Edge.END ->
                if (layoutDirection == LayoutDirection.Rtl) PhysicalSide.LEFT else PhysicalSide.RIGHT
            Edge.PHYSICAL_LEFT -> PhysicalSide.LEFT
            Edge.PHYSICAL_RIGHT -> PhysicalSide.RIGHT
        }

    public fun isLogicalEdge(edge: Edge): Boolean = edge == Edge.START || edge == Edge.END
}

public enum class Edge {
    START,
    END,
    /** Intentional absolute left (rare). */
    PHYSICAL_LEFT,
    /** Intentional absolute right (rare). */
    PHYSICAL_RIGHT,
}

public enum class PhysicalSide {
    LEFT,
    RIGHT,
}

/**
 * Lint-friendly token list: code review should prefer these over `left`/`right` in UI.
 */
public object LayoutEdgeTokens {
    public const val START: String = "start"
    public const val END: String = "end"
    public val ForbiddenUiTokens: Set<String> = setOf("alignLeft", "alignRight", "paddingLeft", "paddingRight")
}

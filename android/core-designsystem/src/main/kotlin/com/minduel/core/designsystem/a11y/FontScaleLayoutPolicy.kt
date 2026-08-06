package com.minduel.core.designsystem.a11y

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minduel.core.designsystem.MinduelDesignTokens

/**
 * Font and display scaling without clipping, inaccessible actions, or overlapping safety controls
 * (ticket 2342 / KB §8.6 / §34).
 *
 * Supported text scales align with [com.minduel.feature.settings.AccessibilitySettings]
 * (1.0f..2.0f). Display density scaling is handled by the platform; this policy keeps touch targets
 * and safety chrome usable under large fonts.
 */
public object FontScaleLayoutPolicy {
    public const val MIN_FONT_SCALE: Float = 1.0f
    public const val MAX_FONT_SCALE: Float = 2.0f

    /** Extra vertical budget for multi-line labels at large scale. */
    public const val LINE_HEIGHT_MULTIPLIER_AT_MAX: Float = 1.35f

    public fun clampFontScale(scale: Float): Float = scale.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)

    public fun isSupportedFontScale(scale: Float): Boolean = scale in MIN_FONT_SCALE..MAX_FONT_SCALE

    /**
     * Interactive controls grow with font scale but never fall below 48 dp.
     */
    public fun minInteractiveSize(fontScale: Float): Dp {
        val scale = clampFontScale(fontScale)
        val scaled = MinduelDesignTokens.MinimumTouchTargetDp * scale
        return scaled.coerceAtLeast(MinduelDesignTokens.MinimumTouchTargetDp.toFloat()).dp
    }

    /**
     * Body text size in sp so Compose still applies user fontScale (sp, not dp).
     */
    public fun bodyTextSp(baseSp: Float = 16f): TextUnit = baseSp.sp

    /**
     * Soft wrap preferred; max lines unlimited for safety-critical copy.
     */
    public fun maxLinesForSafetyCopy(): Int = Int.MAX_VALUE

    public fun maxLinesForSecondaryLabel(fontScale: Float): Int =
        if (clampFontScale(fontScale) >= 1.5f) Int.MAX_VALUE else 3

    /**
     * Safety control stack (mute / leave / report / block) must remain non-overlapping.
     * Returns required vertical gap between controls at the given scale.
     */
    public fun safetyControlSpacing(fontScale: Float): Dp {
        val scale = clampFontScale(fontScale)
        return (8f * scale).coerceAtLeast(8f).dp
    }

    /**
     * Bottom/end safety chrome reserves space so primary content does not cover actions.
     */
    public fun safetyChromeMinHeight(fontScale: Float, controlCount: Int = 4): Dp {
        require(controlCount >= 1)
        val control = minInteractiveSize(fontScale)
        val gap = safetyControlSpacing(fontScale)
        // Stack: n controls + (n-1) gaps
        return control * controlCount + gap * (controlCount - 1)
    }

    /**
     * Detect layout risk: content box too short for safety chrome + one line of text.
     */
    public fun wouldClipSafetyControls(
        availableHeightDp: Float,
        fontScale: Float,
        controlCount: Int = 4,
    ): Boolean {
        val required = safetyChromeMinHeight(fontScale, controlCount).value
        // One line of text (~24sp ≈ 24dp at scale 1, grows with scale)
        val textBand = 24f * clampFontScale(fontScale)
        return availableHeightDp < required + textBand
    }

    public fun scrollRequiredWhenScaled(
        contentHeightDp: Float,
        viewportHeightDp: Float,
        fontScale: Float,
    ): Boolean {
        val scaledContent = contentHeightDp * clampFontScale(fontScale).coerceAtLeast(1f)
        return scaledContent > viewportHeightDp
    }
}

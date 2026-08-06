package com.minduel.core.designsystem.a11y

import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.minduel.core.designsystem.MinduelDesignTokens

/**
 * Minimum interactive target sizes (ticket 2336 / KB §34 / WCAG 2.2 target size intent).
 * Android: ≥ 48 dp; admin-web equivalent is 44 CSS px (see `--md-min-target`).
 */
public object TouchTargetPolicy {
    public val MinimumAndroidDp: Dp = MinduelDesignTokens.MinimumTouchTargetDp.dp

    /** CSS px equivalent documented for admin-web parity. */
    public const val MinimumAdminWebCssPx: Int = 44

    public fun meetsAndroidMinimum(widthDp: Float, heightDp: Float): Boolean =
        widthDp >= MinduelDesignTokens.MinimumTouchTargetDp &&
            heightDp >= MinduelDesignTokens.MinimumTouchTargetDp

    public fun meetsAdminWebMinimum(widthPx: Float, heightPx: Float): Boolean =
        widthPx >= MinimumAdminWebCssPx && heightPx >= MinimumAdminWebCssPx

    public fun clampToMinimum(sizeDp: Dp): Dp =
        if (sizeDp < MinimumAndroidDp) MinimumAndroidDp else sizeDp
}

/** Compose helper: enforce min 48.dp interactive box. */
public fun Modifier.minimumTouchTarget(): Modifier =
    this.defaultMinSize(
        minWidth = TouchTargetPolicy.MinimumAndroidDp,
        minHeight = TouchTargetPolicy.MinimumAndroidDp,
    )

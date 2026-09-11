package com.minduel.core.designsystem

import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Shared elevation treatment for floating Minduel surfaces.
 *
 * Uses a tonal outline instead of a blur layer. This keeps the hierarchy visible while avoiding
 * per-frame shadow rasterization when a surface moves inside a scrolling container.
 */
public fun Modifier.minduelElevation(
    elevation: Dp,
    shape: Shape = RectangleShape,
    clip: Boolean = false,
    ambientColor: Color = Color.Black,
    spotColor: Color = Color.Black,
): Modifier {
    if (elevation <= 0.dp) return this
    val tint = if (spotColor != Color.Black) spotColor else ambientColor
    val alpha = when {
        elevation >= 8.dp -> 0.14f
        elevation >= 5.dp -> 0.11f
        else -> 0.08f
    }
    val outlined = border(width = 1.dp, color = tint.copy(alpha = alpha), shape = shape)
    return if (clip) outlined.clip(shape) else outlined
}

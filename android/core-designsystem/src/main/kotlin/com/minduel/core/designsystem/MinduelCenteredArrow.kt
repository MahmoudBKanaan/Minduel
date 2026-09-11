package com.minduel.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

@Composable
public fun MinduelForwardArrow(
    modifier: Modifier = Modifier,
    color: Color = Color(0xFF08775C),
) {
    MinduelCenteredArrow(
        pointsLeft = LocalLayoutDirection.current == LayoutDirection.Rtl,
        modifier = modifier,
        color = color,
    )
}

@Composable
public fun MinduelCenteredArrow(
    pointsLeft: Boolean,
    modifier: Modifier = Modifier,
    color: Color = Color(0xFF08775C),
) {
    Canvas(modifier = modifier) {
        val centerY = size.height / 2f
        val tailX = if (pointsLeft) size.width * 0.78f else size.width * 0.22f
        val headX = if (pointsLeft) size.width * 0.22f else size.width * 0.78f
        val headDirection = if (pointsLeft) 1f else -1f
        val strokeWidth = 3.dp.toPx()

        drawLine(color, Offset(tailX, centerY), Offset(headX, centerY), strokeWidth, StrokeCap.Round)
        drawLine(
            color,
            Offset(headX, centerY),
            Offset(headX + headDirection * size.width * 0.25f, centerY - size.height * 0.25f),
            strokeWidth,
            StrokeCap.Round,
        )
        drawLine(
            color,
            Offset(headX, centerY),
            Offset(headX + headDirection * size.width * 0.25f, centerY + size.height * 0.25f),
            strokeWidth,
            StrokeCap.Round,
        )
    }
}

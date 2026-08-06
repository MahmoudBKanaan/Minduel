package com.minduel.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.minduel.core.designsystem.theme.ContrastTokens

public object MinduelDesignTokens {
    /** Ticket 2336 — WCAG / platform minimum interactive target. */
    public const val MinimumTouchTargetDp: Int = 48

    /** Admin-web CSS px parity for accessible targets. */
    public const val MinimumAdminTargetCssPx: Int = 44

    public val contrast: ContrastTokens
        get() = ContrastTokens
}

@Composable
public fun MinduelTheme(content: @Composable () -> Unit): Unit {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = MinduelPalette.PrimaryBlue,
            onPrimary = Color.White,
            secondary = MinduelPalette.Teal,
            onSecondary = Color.White,
            tertiary = MinduelPalette.Green,
            background = MinduelPalette.Background,
            onBackground = MinduelPalette.Ink,
            surface = MinduelPalette.Card,
            onSurface = MinduelPalette.Ink,
            error = Color(0xFFB3261E),
        ),
        content = content,
    )
}

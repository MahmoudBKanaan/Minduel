package com.minduel.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

public object MinduelDesignTokens {
    public const val MinimumTouchTargetDp: Int = 48
}

@Composable
public fun MinduelTheme(content: @Composable () -> Unit): Unit {
    MaterialTheme(content = content)
}

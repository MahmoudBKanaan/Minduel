package com.minduel.core.designsystem
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
object MinduelDesignTokens { const val MinimumTouchTargetDp = 48 }
@Composable fun MinduelTheme(content: @Composable () -> Unit) { MaterialTheme(content = content) }

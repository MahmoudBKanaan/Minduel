package com.minduel.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A read-only two-step indicator. Navigation remains controlled by completed onboarding actions. */
@Composable
public fun MinduelOnboardingProgress(
    currentStep: Int,
    stepOneDescription: String,
    stepTwoDescription: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OnboardingStepCircle("1", currentStep == 1, stepOneDescription)
        Box(Modifier.size(width = 38.dp, height = 2.dp).background(Color.White))
        OnboardingStepCircle("2", currentStep == 2, stepTwoDescription)
    }
}

@Composable
private fun OnboardingStepCircle(
    text: String,
    active: Boolean,
    description: String,
) {
    Box(
        Modifier
            .size(38.dp)
            .minduelElevation(4.dp, CircleShape)
            .background(if (active) MinduelPalette.PrimaryBlue else MinduelPalette.Card, CircleShape)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (active) Color.White else MinduelPalette.PrimaryBlue,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 21.sp,
        )
    }
}

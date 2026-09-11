package com.minduel.feature.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import com.minduel.core.designsystem.minduelElevation
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import com.minduel.core.designsystem.LocalMinduelFontFamily
import com.minduel.core.designsystem.MinduelForwardArrow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minduel.core.designsystem.MinduelPalette

const val ONBOARDING_SCREEN_TAG = "onboarding-screen"
const val ONBOARDING_CONTINUE_TAG = "onboarding-continue"

@Composable
fun OnboardingScreen(
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val realMinds = stringResource(R.string.onboarding_real_minds)
    val liveAudio = stringResource(R.string.onboarding_live_audio)
    val walkthroughDescription = stringResource(R.string.cd_walkthrough_correct)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MinduelPalette.Background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .testTag(ONBOARDING_SCREEN_TAG),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(R.drawable.onboarding_hero),
            contentDescription = stringResource(R.string.cd_live_conversation),
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().height(242.dp).padding(top = 14.dp),
        )

        OnboardingHeadline(realMinds, liveAudio)
        OnboardingOverview()
        OnboardingStory(walkthroughDescription)
        OnboardingContinue(onContinue)
    }
}

@Composable
private fun OnboardingHeadline(realMinds: String, liveAudio: String) {
    Column(
        modifier = Modifier.fillMaxWidth().minduelElevation(8.dp, RoundedCornerShape(32.dp))
            .background(MinduelPalette.Card, RoundedCornerShape(32.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = MinduelPalette.Ink)) { append(realMinds) }
                append(" ")
                withStyle(SpanStyle(color = MinduelPalette.PrimaryBlue)) { append(liveAudio) }
            },
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 31.sp,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.onboarding_subtitle),
            color = MinduelPalette.DeepBlue,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier
                .fillMaxWidth()
                .basicMarquee(
                    iterations = Int.MAX_VALUE,
                    repeatDelayMillis = 0,
                    initialDelayMillis = 750,
                    spacing = MarqueeSpacing.fractionOfContainer(0.25f),
                ),
        )
    }
}

@Composable
private fun OnboardingOverview() {
    Column(
        modifier = Modifier.padding(top = 12.dp).fillMaxWidth().minduelElevation(8.dp, RoundedCornerShape(32.dp))
            .background(MinduelPalette.Card, RoundedCornerShape(32.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(stringResource(R.string.onboarding_overview_title), color = MinduelPalette.DeepBlue, fontFamily = LocalMinduelFontFamily.current, fontWeight = FontWeight.Bold, fontSize = 23.sp)
        Text(stringResource(R.string.onboarding_overview_body), color = MinduelPalette.Ink, fontFamily = LocalMinduelFontFamily.current, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun OnboardingStory(walkthroughDescription: String) {
    Column(
        modifier = Modifier.padding(top = 12.dp).fillMaxWidth().aspectRatio(1f)
            .minduelElevation(8.dp, RoundedCornerShape(32.dp))
            .background(MinduelPalette.Card, RoundedCornerShape(32.dp)).padding(12.dp),
    ) {
        Text(stringResource(R.string.onboarding_story_title), color = MinduelPalette.DeepBlue, fontFamily = LocalMinduelFontFamily.current, fontWeight = FontWeight.Bold, fontSize = 23.sp)
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .semantics { contentDescription = walkthroughDescription },
        ) {
            Image(
                painter = painterResource(R.drawable.onboarding_walkthrough),
                contentDescription = null,
                modifier = Modifier.fillMaxSize().scale(1.1f),
                contentScale = ContentScale.Fit,
            )
        }
    }
}

@Composable
private fun OnboardingContinue(onContinue: () -> Unit) {
    Row(
        modifier = Modifier.padding(top = 14.dp, bottom = 16.dp).fillMaxWidth().height(64.dp)
            .minduelElevation(7.dp, RoundedCornerShape(30.dp))
            .background(MinduelPalette.PrimaryBlue, RoundedCornerShape(30.dp))
            .clickable(role = Role.Button, onClick = onContinue).padding(horizontal = 18.dp)
            .testTag(ONBOARDING_CONTINUE_TAG),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Spacer(Modifier.size(48.dp))
        Text(stringResource(R.string.onboarding_continue), color = Color.White, fontFamily = LocalMinduelFontFamily.current, fontWeight = FontWeight.Bold, fontSize = 34.sp)
        Box(Modifier.size(48.dp).minduelElevation(4.dp, CircleShape).background(MinduelPalette.Card, CircleShape), contentAlignment = Alignment.Center) {
            MinduelForwardArrow(Modifier.size(24.dp))
        }
    }
}

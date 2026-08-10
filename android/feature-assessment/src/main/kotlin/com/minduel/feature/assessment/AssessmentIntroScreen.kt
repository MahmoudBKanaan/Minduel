@file:Suppress("FunctionName") // Compose entry points intentionally use PascalCase.

package com.minduel.feature.assessment

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minduel.core.designsystem.LocalMinduelFontFamily
import com.minduel.core.designsystem.MinduelForwardArrow
import com.minduel.core.designsystem.MinduelBrand
import com.minduel.core.designsystem.MinduelPalette

public const val ASSESSMENT_INTRO_SCREEN_TAG: String = "assessment-intro-screen"

public data class AssessmentIntroUiState(
    val totalItems: Int = 100,
    val answeredItems: Int = 0,
    val loading: Boolean = false,
    val ready: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false,
)

@Composable
public fun AssessmentIntroScreen(
    state: AssessmentIntroUiState,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(MinduelPalette.Background)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .testTag(ASSESSMENT_INTRO_SCREEN_TAG),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MinduelBrand(
            horizontal = true,
            logoSize = 86.dp,
            wordmarkSize = 50.sp,
            taglineSize = 19.sp,
            modifier = Modifier.padding(top = 14.dp),
        )
        Image(
            painterResource(R.drawable.assessment_intro_hero),
            stringResource(R.string.cd_assessment_hero),
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().height(190.dp).padding(horizontal = 22.dp),
        )
        AssessmentProfileCard(totalItems = state.totalItems)
        AssessmentInfoCard()
        IntroMessage(message = state.message, isError = state.isError)
        AssessmentStartButton(loading = state.loading, onStart = onStart)
    }
}

@Composable
private fun AssessmentProfileCard(totalItems: Int): Unit =
    Column(
        Modifier
            .fillMaxWidth()
            .shadow(8.dp, RoundedCornerShape(34.dp))
            .background(MinduelPalette.Card, RoundedCornerShape(34.dp))
            .padding(horizontal = 18.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(64.dp)
                .shadow(6.dp, RoundedCornerShape(32.dp))
                .background(MinduelPalette.Card, RoundedCornerShape(32.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(R.string.assessment_profile_title),
                color = MinduelPalette.DeepBlue,
                fontFamily = LocalMinduelFontFamily.current,
                fontWeight = FontWeight.Bold,
                fontSize = 27.sp,
                textAlign = TextAlign.Center,
            )
        }
        FeatureBar(R.drawable.assessment_questions, pluralStringResource(R.plurals.assessment_questions_format, totalItems, totalItems))
        FeatureBar(R.drawable.assessment_time, stringResource(R.string.assessment_estimated_time))
        FeatureBar(R.drawable.assessment_lamp, stringResource(R.string.assessment_play_smarter))
    }

@Composable
private fun AssessmentInfoCard(): Unit =
    Row(
        Modifier
            .padding(top = 14.dp)
            .fillMaxWidth()
            .shadow(6.dp, RoundedCornerShape(30.dp))
            .background(Color(0xFF57B18F), RoundedCornerShape(30.dp))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.assessment_info_title),
                color = Color.White,
                fontFamily = LocalMinduelFontFamily.current,
                fontWeight = FontWeight.Bold,
                fontSize = 27.sp,
            )
            Text(
                stringResource(R.string.assessment_info_body),
                color = Color.White,
                fontFamily = LocalMinduelFontFamily.current,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                lineHeight = 17.sp,
            )
        }
        Image(
            painterResource(R.drawable.assessment_info),
            stringResource(R.string.cd_assessment_info),
            modifier = Modifier.size(56.dp),
            contentScale = ContentScale.Fit,
        )
    }

@Composable
private fun IntroMessage(
    message: String?,
    isError: Boolean,
) {
    if (message != null) {
        Text(
            message,
            color = if (isError) Color(0xFFB3261E) else Color(0xFF08775C),
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
    }
}

@Composable
private fun AssessmentStartButton(
    loading: Boolean,
    onStart: () -> Unit,
): Unit =
    Row(
        Modifier
            .padding(top = 14.dp, bottom = 16.dp)
            .fillMaxWidth()
            .height(64.dp)
            .shadow(7.dp, RoundedCornerShape(32.dp))
            .background(if (loading) Color(0xFF94ACD2) else MinduelPalette.PrimaryBlue, RoundedCornerShape(32.dp))
            .clickable(enabled = !loading, role = Role.Button, onClick = onStart)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Spacer(Modifier.size(48.dp))
        Text(
            if (loading) stringResource(R.string.assessment_loading) else stringResource(R.string.assessment_start),
            color = Color.White,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 31.sp,
        )
        Box(
            Modifier.size(48.dp).shadow(4.dp, CircleShape).background(MinduelPalette.Card, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            MinduelForwardArrow(Modifier.size(24.dp))
        }
    }

@Composable
private fun FeatureBar(
    icon: Int,
    text: String,
) {
    Row(
        Modifier
            .width(280.dp)
            .height(54.dp)
            .shadow(5.dp, RoundedCornerShape(28.dp))
            .background(MinduelPalette.PrimaryBlue, RoundedCornerShape(28.dp))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Image(painterResource(icon), null, modifier = Modifier.size(34.dp), contentScale = ContentScale.Fit)
        Text(text, color = Color.White, fontFamily = LocalMinduelFontFamily.current, fontWeight = FontWeight.Bold, fontSize = 20.sp)
    }
}

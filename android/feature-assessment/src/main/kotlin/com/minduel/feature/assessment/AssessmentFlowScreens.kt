@file:Suppress("TooManyFunctions", "FunctionName") // Compose entry points intentionally use PascalCase.

package com.minduel.feature.assessment

import androidx.annotation.DrawableRes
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
import androidx.compose.ui.draw.rotate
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

public const val ASSESSMENT_QUESTION_SCREEN_TAG: String = "assessment-question-screen"
public const val ASSESSMENT_RESULTS_SCREEN_TAG: String = "assessment-results-screen"

public data class AssessmentQuestionUiState(
    val currentOrder: Int = 1,
    val totalItems: Int = 100,
    val wording: String = "",
    val optionA: String = "No",
    val optionB: String = "Yes",
    val selectedAnswer: Int? = null,
    val busy: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false,
)

public data class AffinitySummaryItem(
    val id: String,
    val title: String,
    val body: String,
)

public data class AffinityResultsUiState(
    val totalItems: Int = 100,
    val sections: List<AffinitySummaryItem> = emptyList(),
    val confidenceBand: String = "",
    val qualityNotice: String = "",
    val matchingUse: Boolean = false,
    val retakeAllowedAt: String? = null,
    val loading: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false,
)

@Composable
public fun AssessmentQuestionScreen(
    state: AssessmentQuestionUiState,
    onBack: () -> Unit,
    onAnswer: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(MinduelPalette.Background)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .testTag(ASSESSMENT_QUESTION_SCREEN_TAG),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        QuestionHeader(state = state, onBack = onBack)
        QuestionHero()
        Image(
            painterResource(R.drawable.assessment_swipe),
            stringResource(R.string.cd_assessment_swipe),
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().height(190.dp),
        )
        QuestionAnswers(state = state, onAnswer = onAnswer)
        QuestionCard(wording = state.wording)
        AssessmentMessage(message = state.message, isError = state.isError)
    }
}

@Composable
public fun AssessmentResultsScreen(
    state: AffinityResultsUiState,
    onBack: () -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val icons =
        listOf(
            R.drawable.assessment_trait_philosophy,
            R.drawable.assessment_trait_search,
            R.drawable.assessment_trait_chip,
            R.drawable.assessment_trait_brain,
            R.drawable.assessment_trait_group,
            R.drawable.assessment_trait_pen,
            R.drawable.assessment_trait_thinking,
        )
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(MinduelPalette.Background)
                .verticalScroll(rememberScrollState())
                .testTag(ASSESSMENT_RESULTS_SCREEN_TAG),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ResultsHeader(onBack = onBack)
        Image(
            painterResource(R.drawable.assessment_results_hero),
            stringResource(R.string.cd_assessment_results_hero),
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth().height(190.dp),
        )
        ResultsCompletionCard(state = state)
        AffinitySummaryCard(state = state, icons = icons)
        ResultsMoreCard()
        ResultsContinueButton(onContinue = onContinue)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun QuestionHeader(
    state: AssessmentQuestionUiState,
    onBack: () -> Unit,
): Unit =
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        CircleBack(onBack)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                stringResource(R.string.assessment_progress, state.currentOrder, state.totalItems),
                color = MinduelPalette.PrimaryBlue,
                fontFamily = LocalMinduelFontFamily.current,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Step("1", false)
                Box(Modifier.width(70.dp).height(2.dp).background(Color.White))
                Step("2", true)
            }
        }
        Spacer(Modifier.size(54.dp))
    }

@Composable
private fun QuestionHero(): Unit =
    Row(
        Modifier.fillMaxWidth().height(174.dp).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painterResource(R.drawable.assessment_question_microphone),
            null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.weight(1f).height(168.dp),
        )
        MinduelBrand(horizontal = false, logoSize = 104.dp, wordmarkSize = 36.sp, taglineSize = 13.sp, modifier = Modifier.weight(1f))
    }

@Composable
private fun QuestionAnswers(
    state: AssessmentQuestionUiState,
    onAnswer: (Int) -> Unit,
): Unit =
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        AnswerCircle(
            state.optionA.ifBlank {
                stringResource(R.string.assessment_no)
            },
            "assessment-answer-no",
            Color(0xFFFF5B57),
            !state.busy,
            state.selectedAnswer == 0,
        ) { onAnswer(0) }
        AnswerCircle(
            state.optionB.ifBlank { stringResource(R.string.assessment_yes) },
            "assessment-answer-yes",
            Color(0xFF57B18F),
            !state.busy,
            state.selectedAnswer == 1,
        ) { onAnswer(1) }
    }

@Composable
private fun QuestionCard(wording: String): Unit =
    Box(
        Modifier.fillMaxWidth().height(320.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(248.dp)
                .rotate(45f)
                .shadow(8.dp, RoundedCornerShape(44.dp))
                .background(MinduelPalette.Card, RoundedCornerShape(44.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                wording.ifBlank { stringResource(R.string.assessment_question_unavailable) },
                color = MinduelPalette.PrimaryBlue,
                fontFamily = LocalMinduelFontFamily.current,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                lineHeight = 28.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(205.dp).rotate(-45f),
            )
        }
    }

@Composable
private fun AssessmentMessage(
    message: String?,
    isError: Boolean,
) {
    if (message != null) {
        Text(
            message,
            color = if (isError) Color(0xFFB3261E) else Color(0xFF08775C),
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
        )
    }
}

@Composable
private fun ResultsHeader(onBack: () -> Unit): Unit =
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleBack(onBack)
        Column(Modifier.padding(start = 18.dp)) {
            Text(
                stringResource(R.string.assessment_results_title),
                color = MinduelPalette.PrimaryBlue,
                fontFamily = LocalMinduelFontFamily.current,
                fontWeight = FontWeight.Bold,
                fontSize = 31.sp,
            )
            Text(
                stringResource(R.string.assessment_results_subtitle),
                color = MinduelPalette.Ink,
                fontFamily = LocalMinduelFontFamily.current,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
            )
        }
    }

@Composable
private fun ResultsCompletionCard(state: AffinityResultsUiState): Unit =
    Column(
        Modifier
            .padding(horizontal = 24.dp, vertical = 12.dp)
            .fillMaxWidth()
            .shadow(7.dp, RoundedCornerShape(28.dp))
            .background(MinduelPalette.Card, RoundedCornerShape(28.dp))
            .padding(18.dp),
    ) {
        Text(
            stringResource(R.string.assessment_nice_work),
            color = MinduelPalette.PrimaryBlue,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 29.sp,
        )
        Text(
            pluralStringResource(R.plurals.assessment_finished_format, state.totalItems, state.totalItems),
            color = MinduelPalette.Ink,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            lineHeight = 20.sp,
        )
        if (state.qualityNotice.isNotBlank()) {
            Text(
                state.qualityNotice,
                color = Color(0xFF08775C),
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        if (state.confidenceBand.isNotBlank()) {
            Text(
                stringResource(R.string.assessment_confidence, state.confidenceBand),
                color = MinduelPalette.DeepBlue,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        Text(
            if (state.retakeAllowedAt ==
                null
            ) {
                stringResource(R.string.assessment_retake_unavailable)
            } else {
                stringResource(R.string.assessment_retake_at, state.retakeAllowedAt)
            },
            color = MinduelPalette.Ink,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 4.dp),
        )
    }

@Composable
private fun AffinitySummaryCard(
    state: AffinityResultsUiState,
    icons: List<Int>,
): Unit =
    Column(
        Modifier
            .padding(horizontal = 24.dp)
            .fillMaxWidth()
            .shadow(7.dp, RoundedCornerShape(30.dp))
            .background(MinduelPalette.Card, RoundedCornerShape(30.dp))
            .padding(16.dp),
    ) {
        Text(
            stringResource(R.string.assessment_your_affinity),
            color = MinduelPalette.PrimaryBlue,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 28.sp,
        )
        val shown = state.sections.take(6)
        shown.chunked(3).forEachIndexed { rowIndex, row ->
            Row(
                Modifier.fillMaxWidth().padding(
                    top =
                        if (rowIndex ==
                            0
                        ) {
                            12.dp
                        } else {
                            8.dp
                        },
                ),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEachIndexed { column, section ->
                    val index = rowIndex * 3 + column
                    SummaryTile(section, icons[index % icons.size], Modifier.weight(1f))
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (shown.isEmpty()) {
            Text(
                if (state.loading) {
                    stringResource(R.string.assessment_completing)
                } else {
                    state.message
                        ?: stringResource(R.string.assessment_summary_failed)
                },
                color = if (state.loading) MinduelPalette.PrimaryBlue else Color(0xFFB3261E),
                modifier = Modifier.padding(12.dp),
            )
        }
    }

@Composable
private fun ResultsMoreCard(): Unit =
    Row(
        Modifier
            .padding(horizontal = 24.dp, vertical = 14.dp)
            .fillMaxWidth()
            .shadow(6.dp, RoundedCornerShape(28.dp))
            .background(Color(0xFF57B18F), RoundedCornerShape(28.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(R.drawable.assessment_trait_brain), null, Modifier.size(44.dp))
        Column(Modifier.padding(start = 12.dp)) {
            Text(
                stringResource(R.string.assessment_more_title),
                color = Color.White,
                fontFamily = LocalMinduelFontFamily.current,
                fontWeight = FontWeight.Bold,
                fontSize = 21.sp,
            )
            Text(
                stringResource(R.string.assessment_more_body),
                color = Color.White,
                fontFamily = LocalMinduelFontFamily.current,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
            )
        }
    }

@Composable
private fun ResultsContinueButton(onContinue: () -> Unit): Unit =
    Row(
        Modifier
            .padding(horizontal = 24.dp)
            .fillMaxWidth()
            .height(64.dp)
            .shadow(7.dp, RoundedCornerShape(32.dp))
            .background(
                MinduelPalette.PrimaryBlue,
                RoundedCornerShape(32.dp),
            ).clickable(role = Role.Button, onClick = onContinue)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Spacer(Modifier.size(44.dp))
        Text(
            stringResource(R.string.assessment_another_conversation),
            color = Color.White,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 27.sp,
        )
        Box(Modifier.size(44.dp).background(MinduelPalette.Card, CircleShape), contentAlignment = Alignment.Center) {
            MinduelForwardArrow(Modifier.size(22.dp))
        }
    }

@Composable private fun CircleBack(onBack: () -> Unit): Unit =
    Box(
        Modifier
            .size(
                54.dp,
            ).shadow(6.dp, CircleShape)
            .background(MinduelPalette.Card, CircleShape)
            .clickable(role = Role.Button, onClick = onBack),
        contentAlignment = Alignment.Center,
    ) { Text("←", color = MinduelPalette.PrimaryBlue, fontSize = 34.sp, fontWeight = FontWeight.Bold) }

@Composable private fun Step(
    text: String,
    active: Boolean,
): Unit =
    Box(
        Modifier
            .size(
                38.dp,
            ).shadow(4.dp, CircleShape)
            .background(if (active) MinduelPalette.PrimaryBlue else MinduelPalette.Card, CircleShape),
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

@Composable private fun AnswerCircle(
    text: String,
    testTag: String,
    color: Color,
    enabled: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
): Unit =
    Box(
        Modifier
            .size(
                if (selected) 90.dp else 82.dp,
            ).testTag(testTag)
            .shadow(
                if (selected) 10.dp else 6.dp,
                CircleShape,
            ).background(
                if (enabled) color else Color(0xFFB5B5B5),
                CircleShape,
            ).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = Color.White,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 27.sp,
            textAlign = TextAlign.Center,
        )
    }

@Composable private fun SummaryTile(
    item: AffinitySummaryItem,
    @DrawableRes icon: Int,
    modifier: Modifier,
): Unit =
    Column(
        modifier
            .height(
                104.dp,
            ).shadow(5.dp, RoundedCornerShape(24.dp))
            .background(MinduelPalette.Card, RoundedCornerShape(24.dp))
            .padding(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(painterResource(icon), null, Modifier.size(52.dp), contentScale = ContentScale.Fit)
        Text(
            item.title,
            color = Color(0xFF08665F),
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            maxLines = 2,
            textAlign = TextAlign.Center,
        )
    }

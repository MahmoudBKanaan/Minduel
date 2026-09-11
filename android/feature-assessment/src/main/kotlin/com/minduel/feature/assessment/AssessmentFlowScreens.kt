@file:Suppress("TooManyFunctions", "FunctionName") // Compose entry points intentionally use PascalCase.

package com.minduel.feature.assessment

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minduel.core.designsystem.MinduelCenteredArrow
import com.minduel.core.designsystem.LocalMinduelFontFamily
import com.minduel.core.designsystem.MinduelForwardArrow
import com.minduel.core.designsystem.MinduelBrand
import com.minduel.core.designsystem.MinduelPalette
import com.minduel.core.designsystem.minduelElevation

public const val ASSESSMENT_QUESTION_SCREEN_TAG: String = "assessment-question-screen"
public const val ASSESSMENT_RESULTS_SCREEN_TAG: String = "assessment-results-screen"

public data class AssessmentQuestionUiState(
    val versionId: String? = null,
    val currentOrder: Int = 1,
    val batchStartOrder: Int = 1,
    val batchEndOrder: Int = 8,
    val dimensionId: Int = 1,
    val contentLanguage: String = "en",
    val totalItems: Int = 128,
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
    val totalItems: Int = 128,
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
    val prompt = AssessmentYesNoPrompts.wording(state.versionId, state.currentOrder)
    if (prompt == null) {
        SourceAlternativesScreen(state, onBack, onAnswer, modifier)
        return
    }
    BoxWithConstraints(modifier.fillMaxSize().background(MinduelPalette.Background)
        .testTag(ASSESSMENT_QUESTION_SCREEN_TAG)) {
        val availableWidth = maxWidth
        val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        // Preserve the reference proportions; scroll vertically on short screens or large text.
        val canvasHeight = maxOf(maxHeight, availableWidth * 1.90f * fontScale)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            QuestionHeader(state, onBack, !state.busy, Modifier.height(canvasHeight * 0.075f).padding(top = 10.dp))
            QuestionHero(compact = availableWidth < 350.dp, Modifier.height(canvasHeight * 0.235f))
            Image(painterResource(R.drawable.assessment_swipe), stringResource(R.string.cd_assessment_swipe),
                Modifier.fillMaxWidth(0.58f).height(canvasHeight * 0.235f), contentScale = ContentScale.Fit)
            QuestionAnswerArea(state.copy(wording = prompt), onAnswer,
                Modifier.fillMaxWidth().height(canvasHeight * 0.44f))
            if (state.busy) Text(stringResource(R.string.assessment_saving), color = MinduelPalette.PrimaryBlue)
            AssessmentMessage(state.message, state.isError)
            if (java.util.Locale.getDefault().language == "ar" && state.contentLanguage == "en") {
                Text(stringResource(R.string.assessment_english_content), fontSize = 14.sp,
                    color = MinduelPalette.Ink, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** Unknown packs retain their actual alternatives instead of receiving unrelated Yes/No wording. */
@Composable
private fun SourceAlternativesScreen(
    state: AssessmentQuestionUiState,
    onBack: () -> Unit,
    onAnswer: (Int) -> Unit,
    modifier: Modifier,
) {
    Column(
        modifier.fillMaxSize().background(MinduelPalette.Background)
            .verticalScroll(rememberScrollState()).padding(20.dp).testTag(ASSESSMENT_QUESTION_SCREEN_TAG),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        QuestionHeader(state, onBack, !state.busy, Modifier.height(80.dp))
        Text(
            stringResource(R.string.assessment_batch_progress, state.currentOrder - state.batchStartOrder + 1,
                state.batchEndOrder - state.batchStartOrder + 1, (state.batchStartOrder - 1) / 8 + 1),
            color = MinduelPalette.PrimaryBlue, fontSize = 18.sp, textAlign = TextAlign.Center,
        )
        val dimension = (state.dimensionId - 1).coerceIn(0, 31)
        Image(painterResource(AssessmentDimensions.icons[dimension]), AssessmentDimensions.names[dimension],
            modifier = Modifier.size(90.dp), contentScale = ContentScale.Fit)
        Text(AssessmentDimensions.names[dimension], color = MinduelPalette.PrimaryBlue,
            fontWeight = FontWeight.Bold, fontSize = 22.sp, textAlign = TextAlign.Center)
        if (java.util.Locale.getDefault().language == "ar" && state.contentLanguage == "en") {
            Text(stringResource(R.string.assessment_english_content), fontSize = 14.sp,
                color = MinduelPalette.Ink, textAlign = TextAlign.Center)
        }
        Text(state.wording, modifier = Modifier.fillMaxWidth()
            .minduelElevation(8.dp, RoundedCornerShape(32.dp)).background(MinduelPalette.Card, RoundedCornerShape(32.dp))
            .padding(24.dp), color = MinduelPalette.PrimaryBlue, fontSize = 23.sp,
            lineHeight = 30.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        listOf(AssessmentAnswer.NO to state.optionA, AssessmentAnswer.YES to state.optionB).forEach { (answer, text) ->
            val chosen = state.selectedAnswer == answer
            val shape = RoundedCornerShape(24.dp)
            Text(text, modifier = Modifier.fillMaxWidth().minduelElevation(5.dp, shape)
                .background(if (chosen) MinduelPalette.PrimaryBlue else MinduelPalette.Card, shape)
                .clip(shape).clickable(enabled = !state.busy, role = Role.Button) { onAnswer(answer) }
                .testTag(if (answer == AssessmentAnswer.NO) "assessment-answer-no" else "assessment-answer-yes")
                .padding(22.dp), color = if (chosen) Color.White else MinduelPalette.PrimaryBlue,
                fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 27.sp, textAlign = TextAlign.Center)
        }
        if (state.busy) Text(stringResource(R.string.assessment_saving), color = MinduelPalette.PrimaryBlue)
        AssessmentMessage(state.message, state.isError)
    }
}

@Composable
public fun AssessmentBatchCompleteScreen(answeredItems: Int, onContinue: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().background(MinduelPalette.Background).verticalScroll(rememberScrollState())
        .padding(28.dp).testTag("assessment-batch-complete"),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
        Spacer(Modifier.height(40.dp))
        Image(painterResource(R.drawable.assessment_intro_hero), null, Modifier.fillMaxWidth().height(190.dp))
        Text(stringResource(R.string.assessment_batch_complete), fontSize = 30.sp, fontWeight = FontWeight.Bold,
            color = MinduelPalette.PrimaryBlue, textAlign = TextAlign.Center)
        Text(stringResource(R.string.assessment_saved_progress, answeredItems), fontSize = 22.sp,
            color = MinduelPalette.PrimaryBlue, textAlign = TextAlign.Center)
        Text(stringResource(R.string.assessment_next_batch), fontSize = 18.sp, color = MinduelPalette.Ink,
            textAlign = TextAlign.Center)
        Text(stringResource(R.string.assessment_play), modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(28.dp)).background(MinduelPalette.PrimaryBlue)
            .clickable(role = Role.Button, onClick = onContinue).padding(24.dp),
            fontSize = 24.sp, color = Color.White, textAlign = TextAlign.Center)
    }
}

@Composable
public fun AssessmentResultsScreen(
    state: AffinityResultsUiState,
    onBack: () -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val icons = AssessmentDimensions.icons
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
    enabled: Boolean,
    modifier: Modifier = Modifier,
): Unit =
    Box(
        modifier.fillMaxWidth(),
    ) {
        CircleBack(
            onBack = onBack,
            enabled = enabled,
            modifier = Modifier.align(Alignment.CenterStart),
        )
        val dimension = (state.dimensionId - 1).coerceIn(0, 31)
        Image(painterResource(AssessmentDimensions.icons[dimension]), AssessmentDimensions.names[dimension],
            Modifier.align(Alignment.CenterEnd).size(36.dp).testTag("assessment-dimension"))
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                stringResource(R.string.assessment_progress,
                    state.currentOrder - state.batchStartOrder + 1,
                    state.batchEndOrder - state.batchStartOrder + 1),
                color = MinduelPalette.PrimaryBlue,
                fontFamily = LocalMinduelFontFamily.current,
                fontWeight = FontWeight.Bold,
                fontSize = 21.sp,
                lineHeight = 22.sp,
            )
            QuestionSteps()
        }
    }

@Composable
private fun QuestionSteps() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (step in 1..2) {
            if (step == 2) Box(Modifier.width(72.dp).height(2.dp).background(Color.White))
            val description = stringResource(if (step == 1) R.string.assessment_step_one_complete
                else R.string.assessment_step_two_current)
            Box(Modifier.size(28.dp).minduelElevation(4.dp, CircleShape, clip = false)
                .background(if (step == 1) MinduelPalette.Card else MinduelPalette.PrimaryBlue, CircleShape)
                .semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
                Text(step.toString(), color = if (step == 1) MinduelPalette.PrimaryBlue else Color.White,
                    fontFamily = LocalMinduelFontFamily.current, fontWeight = FontWeight.Bold, fontSize = 21.sp)
            }
        }
    }
}

@Composable
private fun QuestionHero(
    compact: Boolean,
    modifier: Modifier = Modifier,
): Unit =
    Row(
        modifier.fillMaxWidth().padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painterResource(R.drawable.assessment_question_microphone),
            null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.weight(1.08f).fillMaxSize(),
        )
        MinduelBrand(
            horizontal = false,
            logoSize = if (compact) 100.dp else 124.dp,
            wordmarkSize = if (compact) 35.sp else 42.sp,
            taglineSize = if (compact) 12.sp else 14.sp,
            modifier = Modifier.weight(0.92f),
        )
    }

@Composable
private fun QuestionAnswerArea(
    state: AssessmentQuestionUiState,
    onAnswer: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragOffset by remember(state.currentOrder, state.busy) { mutableFloatStateOf(0f) }
    val answerCallback by rememberUpdatedState(onAnswer)
    val threshold = with(LocalDensity.current) { 64.dp.toPx() }
    // Gestures live on the unrotated parent: physical left/right stay No/Yes, including in RTL.
    BoxWithConstraints(modifier.testTag("assessment-swipe-area")
        .pointerInput(state.currentOrder, state.busy) {
            if (!state.busy) detectHorizontalDragGestures(
                onHorizontalDrag = { change, amount ->
                    change.consume()
                    dragOffset = (dragOffset + amount).coerceIn(-size.width * 0.45f, size.width * 0.45f)
                },
                onDragCancel = { dragOffset = 0f },
                onDragEnd = {
                    val answer = AssessmentSwipe.answerForOffset(dragOffset, threshold)
                    dragOffset = 0f
                    answer?.let(answerCallback)
                },
            )
        }) {
        val availableWidth = maxWidth
        val cardSize = availableWidth * 0.76f
        val circleSize = (availableWidth * 0.22f).coerceIn(64.dp, 84.dp)
        val largeText = LocalDensity.current.fontScale > 1.3f
        Box(Modifier.fillMaxSize().padding(top = if (largeText) circleSize + 16.dp else 0.dp)
            .graphicsLayer { translationX = dragOffset; rotationZ = dragOffset / 50f },
            contentAlignment = Alignment.Center) {
            if (!largeText) Box(Modifier.size(cardSize).graphicsLayer { rotationZ = 45f }
                .minduelElevation(9.dp, RoundedCornerShape(42.dp), clip = false)
                .background(MinduelPalette.Background, RoundedCornerShape(42.dp)))
            val textModifier = if (largeText) Modifier.fillMaxWidth()
                .minduelElevation(6.dp, RoundedCornerShape(28.dp), clip = false)
                .background(MinduelPalette.Card, RoundedCornerShape(28.dp)).padding(20.dp)
                else Modifier.width(availableWidth * 0.65f)
            if (largeText) Text(state.wording, color = MinduelPalette.PrimaryBlue,
                fontFamily = LocalMinduelFontFamily.current, fontWeight = FontWeight.Bold,
                fontSize = 26.sp, lineHeight = 33.sp, textAlign = TextAlign.Center,
                modifier = textModifier.testTag("assessment-question-wording"))
            else AssessmentDiamondText(state.wording, cardSize,
                Modifier.width(availableWidth * 0.90f).testTag("assessment-question-wording"))
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                AnswerCircle(stringResource(R.string.assessment_no), "assessment-answer-no", Color(0xFFFF5B57),
                    !state.busy, state.selectedAnswer == AssessmentAnswer.NO, circleSize) {
                    answerCallback(AssessmentAnswer.NO)
                }
                AnswerCircle(stringResource(R.string.assessment_yes), "assessment-answer-yes", Color(0xFF55AF8E),
                    !state.busy, state.selectedAnswer == AssessmentAnswer.YES, circleSize) {
                    answerCallback(AssessmentAnswer.YES)
                }
            }
        }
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
        CircleBack(onBack = onBack, enabled = true)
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
            .minduelElevation(8.dp, RoundedCornerShape(32.dp))
            .background(MinduelPalette.Card, RoundedCornerShape(32.dp))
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
            .minduelElevation(8.dp, RoundedCornerShape(32.dp))
            .background(MinduelPalette.Card, RoundedCornerShape(32.dp))
            .padding(16.dp),
    ) {
        Text(
            stringResource(R.string.assessment_your_affinity),
            color = MinduelPalette.PrimaryBlue,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 28.sp,
        )
        val shown = state.sections
        shown.forEachIndexed { index, section ->
            Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.Top) {
                Image(painterResource(icons[index % icons.size]), section.title, Modifier.size(52.dp))
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(section.title, color = MinduelPalette.PrimaryBlue, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                    Text(section.body, color = MinduelPalette.Ink, fontSize = 16.sp, lineHeight = 23.sp)
                }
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
            .minduelElevation(7.dp, RoundedCornerShape(32.dp))
            .background(Color(0xFF57B18F), RoundedCornerShape(32.dp))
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
            .minduelElevation(7.dp, RoundedCornerShape(32.dp))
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

@Composable private fun CircleBack(
    onBack: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
): Unit {
    val backDescription = stringResource(R.string.assessment_back)
    Box(
        modifier
            .size(48.dp)
            .minduelElevation(6.dp, CircleShape, clip = false)
            .background(MinduelPalette.Card, CircleShape)
            .semantics {
                contentDescription = backDescription
                if (!enabled) disabled()
            }.alpha(if (enabled) 1f else 0.6f).clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onBack),
        contentAlignment = Alignment.Center,
    ) {
        MinduelCenteredArrow(
            pointsLeft = LocalLayoutDirection.current == LayoutDirection.Ltr,
            color = MinduelPalette.PrimaryBlue,
            modifier = Modifier.size(34.dp),
        )
    }
}

@Composable private fun AnswerCircle(
    text: String,
    testTag: String,
    color: Color,
    enabled: Boolean,
    selected: Boolean,
    size: Dp,
    onClick: () -> Unit,
): Unit =
    Box(
        Modifier
            .size(if (selected) size + 8.dp else size)
            .testTag(testTag)
            .minduelElevation(
                if (selected) 10.dp else 6.dp,
                CircleShape, clip = false,
            ).background(
                if (enabled) color else Color(0xFFB5B5B5),
                CircleShape,
            ).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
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
            ).minduelElevation(7.dp, RoundedCornerShape(28.dp))
            .background(MinduelPalette.Card, RoundedCornerShape(28.dp))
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

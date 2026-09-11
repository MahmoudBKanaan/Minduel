package com.minduel.app

import android.graphics.Bitmap
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import java.util.Locale
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.platform.app.InstrumentationRegistry
import com.minduel.core.designsystem.MinduelTheme
import com.minduel.feature.assessment.AssessmentQuestionScreen
import com.minduel.feature.assessment.AssessmentQuestionUiState
import com.minduel.feature.assessment.AssessmentYesNoPrompts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Synthetic screen state only: these tests never submit answers or change the phone user's account. */
class AssessmentQuestionDesignTest {
    @get:Rule val compose = createComposeRule()

    @Test fun reference_layout_and_physical_swipes_match_binary_answers() {
        val answers = mutableListOf<Int>()
        val state = mutableStateOf(AssessmentQuestionUiState(
            versionId = AssessmentYesNoPrompts.VERSION_ID, currentOrder = 61,
            batchStartOrder = 57, batchEndOrder = 64, dimensionId = 16))
        compose.setContent { AssessmentTestTheme { AssessmentQuestionScreen(state.value, {}, { answers.add(it) }) } }
        compose.onNodeWithText("5/8").assertIsDisplayed()
        compose.onNodeWithTag("assessment-answer-no").assertIsDisplayed()
        compose.onNodeWithTag("assessment-answer-yes").assertIsDisplayed()
        compose.onNodeWithTag("assessment-dimension").assertIsDisplayed()
        capture("assessment-question-design")
        compose.onNodeWithTag("assessment-swipe-area").performTouchInput { swipeLeft() }
        compose.onNodeWithTag("assessment-swipe-area").performTouchInput { swipeRight() }
        compose.onNodeWithTag("assessment-answer-no").performClick()
        compose.onNodeWithTag("assessment-answer-yes").performClick()
        compose.runOnIdle { assertEquals(listOf(-1, 1, -1, 1), answers); state.value = state.value.copy(busy = true) }
        compose.onNodeWithTag("assessment-swipe-area").performTouchInput { swipeRight() }
        compose.runOnIdle { assertEquals(4, answers.size); state.value = state.value.copy(busy = false, currentOrder = 62) }
        compose.onNodeWithTag("assessment-question-wording").assertIsDisplayed()
        capture("assessment-question-next")
    }

    @Test fun short_and_cancelled_swipes_do_not_answer_and_rtl_keeps_physical_direction() {
        val answers = mutableListOf<Int>()
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AssessmentTestTheme { AssessmentQuestionScreen(AssessmentQuestionUiState(
                    versionId = AssessmentYesNoPrompts.VERSION_ID), {}, { answers.add(it) }) }
            }
        }
        compose.onNodeWithTag("assessment-swipe-area").performTouchInput {
            down(center); moveBy(androidx.compose.ui.geometry.Offset(-20f, 0f)); up()
        }
        compose.onNodeWithTag("assessment-swipe-area").performTouchInput {
            down(center); moveBy(androidx.compose.ui.geometry.Offset(-200f, 0f)); cancel()
        }
        compose.runOnIdle { assertEquals(emptyList<Int>(), answers) }
        compose.onNodeWithTag("assessment-swipe-area").performTouchInput { swipeLeft() }
        compose.onNodeWithTag("assessment-swipe-area").performTouchInput { swipeRight() }
        compose.runOnIdle { assertEquals(listOf(-1, 1), answers) }
    }

    @Test fun enlarged_text_keeps_the_longest_prompt_readable() {
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, 2f)) {
                AssessmentTestTheme { AssessmentQuestionScreen(AssessmentQuestionUiState(
                    versionId = AssessmentYesNoPrompts.VERSION_ID, currentOrder = 98,
                    batchStartOrder = 97, batchEndOrder = 104, dimensionId = 25), {}, {}) }
            }
        }
        val question = compose.onNodeWithTag("assessment-question-wording")
        question.performScrollTo().assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        question.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertTrue(layouts.isNotEmpty() && layouts.none { it.hasVisualOverflow })
        capture("assessment-question-large-text")
    }

    private fun capture(name: String) {
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val directory = InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null)!!
        File(directory, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}


@Composable
private fun AssessmentTestTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val configuration = Configuration(context.resources.configuration).apply { setLocale(Locale.ENGLISH) }
    CompositionLocalProvider(LocalContext provides context.createConfigurationContext(configuration)) {
        MinduelTheme(content = content)
    }
}

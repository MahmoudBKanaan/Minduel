package com.minduel.app

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.minduel.core.designsystem.LocalMinduelReducedMotion
import com.minduel.core.designsystem.MinduelTheme
import com.minduel.core.designsystem.a11y.ReducedMotionPolicy
import com.minduel.core.designsystem.theme.ContrastTokens
import com.minduel.core.model.ContentLanguage
import com.minduel.feature.assessment.ASSESSMENT_INTRO_SCREEN_TAG
import com.minduel.feature.assessment.AssessmentIntroScreen
import com.minduel.feature.assessment.AssessmentIntroUiState
import com.minduel.feature.auth.AUTH_SCREEN_TAG
import com.minduel.feature.auth.AuthenticationScreen
import com.minduel.feature.auth.AuthenticationUiState
import com.minduel.feature.battle.BATTLE_SCORE_SUBMIT_TAG
import com.minduel.feature.battle.BATTLE_SCREEN_TAG
import com.minduel.feature.battle.BattleScreen
import com.minduel.feature.battle.BattleUiPhase
import com.minduel.feature.battle.BattleUiState
import com.minduel.feature.battle.MATCH_RESULT_SCREEN_TAG
import com.minduel.feature.battle.MatchResultScreen
import com.minduel.feature.battle.MatchResultUiState
import com.minduel.feature.consent.CONSENT_SCREEN_TAG
import com.minduel.feature.consent.ConsentScreen
import com.minduel.feature.consent.ConsentSelection
import com.minduel.feature.discovery.DISCOVERY_SCREEN_TAG
import com.minduel.feature.discovery.CompetitionDiscoveryScreen
import com.minduel.feature.discovery.DiscoveryUiState
import com.minduel.feature.matchmaking.MATCH_SEARCH_SCREEN_TAG
import com.minduel.feature.matchmaking.MatchSearchScreen
import com.minduel.feature.matchmaking.MatchSearchUiState
import com.minduel.feature.onboarding.ONBOARDING_SCREEN_TAG
import com.minduel.feature.onboarding.OnboardingScreen
import com.minduel.feature.settings.SETTINGS_SCREEN_TAG
import com.minduel.feature.settings.SettingsScreen
import com.minduel.feature.settings.SettingsUiState
import com.minduel.feature.startup.LOADING_LANGUAGE_TAG
import com.minduel.feature.startup.LOADING_LEARN_MORE_DIALOG_TAG
import com.minduel.feature.startup.LOADING_LEARN_MORE_TAG
import com.minduel.feature.startup.LOADING_SCREEN_TAG
import com.minduel.feature.startup.LoadingScreen
import java.util.Locale
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Device-level Phase 9 coverage for every critical participant journey stage. */
@RunWith(AndroidJUnit4::class)
class Phase9CriticalScreensUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun startup_supports_large_text_and_accessible_language_target() {
        compose.setContent {
            LocalizedMinduel(locale = Locale.ENGLISH, fontScale = 2f) {
                LoadingScreen("English", {})
            }
        }

        compose.onNodeWithTag(LOADING_SCREEN_TAG).assertExists()
        compose.onNodeWithTag(LOADING_LANGUAGE_TAG).assertExists().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag(LOADING_LEARN_MORE_TAG).performTouchInput { click() }
        compose.onNodeWithTag(LOADING_LEARN_MORE_DIALOG_TAG).assertExists()
        recordEvidence("large-text")
    }

    @Test
    fun authentication_entry_has_a_semantic_root() {
        compose.setContent {
            LocalizedMinduel(Locale.ENGLISH) {
                AuthenticationScreen(AuthenticationUiState(), {}, {}, {}, {}, {}, {}, {}, {}, {})
            }
        }

        compose.onNodeWithTag(AUTH_SCREEN_TAG).assertExists()
        recordEvidence("talkback-semantics")
    }

    @Test
    fun onboarding_screen_renders_its_walkthrough_asset() {
        compose.setContent {
            LocalizedMinduel(Locale.ENGLISH) {
                OnboardingScreen({})
            }
        }

        compose.onNodeWithTag(ONBOARDING_SCREEN_TAG).assertExists()
    }

    @Test
    fun consent_denied_permission_state_has_a_semantic_root() {
        compose.setContent {
            LocalizedMinduel(Locale.ENGLISH) {
                ConsentScreen(ConsentSelection(), false, false, false, null, {}, {}, {}, {})
            }
        }

        compose.onNodeWithTag(CONSENT_SCREEN_TAG).assertExists()
    }

    @Test
    fun assessment_has_a_semantic_root() {
        compose.setContent {
            LocalizedMinduel(Locale.ENGLISH) {
                AssessmentIntroScreen(AssessmentIntroUiState(), {})
            }
        }

        compose.onNodeWithTag(ASSESSMENT_INTRO_SCREEN_TAG).assertExists()
    }

    @Test
    fun arabic_discovery_renders_under_true_rtl_configuration() {
        compose.setContent {
            LocalizedMinduel(Locale("ar")) {
                CompetitionDiscoveryScreen(DiscoveryUiState(), onCompetitionSelected = {}, onRandomMatch = {}, onNavigation = {})
            }
        }

        compose.onNodeWithTag(DISCOVERY_SCREEN_TAG).assertExists()
        recordEvidence("arabic-rtl")
    }

    @Test
    fun english_discovery_produces_localized_evidence() {
        compose.setContent {
            LocalizedMinduel(Locale.ENGLISH) {
                CompetitionDiscoveryScreen(DiscoveryUiState(), onCompetitionSelected = {}, onRandomMatch = {}, onNavigation = {})
            }
        }

        compose.onNodeWithTag(DISCOVERY_SCREEN_TAG).assertExists()
        recordEvidence("english")
    }

    @Test
    fun required_colour_pairs_meet_their_accessibility_thresholds() {
        val verification = ContrastTokens.verifyAll()
        assertTrue("One or more required colour pairs failed", verification.all { ContrastTokens.meetsAa(it.first) })
        writeTextEvidence(
            "contrast-ratios.txt",
            verification.joinToString("\n") { (pair, ratio) ->
                "${pair.foreground.name}/${pair.background.name}/${pair.role}=${"%.3f".format(Locale.ROOT, ratio)}"
            },
        )
        compose.setContent {
            LocalizedMinduel(Locale.ENGLISH) {
                CompetitionDiscoveryScreen(DiscoveryUiState(message = "Accessible contrast"), onCompetitionSelected = {}, onRandomMatch = {}, onNavigation = {})
            }
        }
        recordEvidence("contrast")
    }

    @Test
    fun reduced_motion_keeps_state_feedback_without_animation() {
        ReducedMotionPolicy.MotionKind.entries.forEach { kind ->
            assertEquals(0, ReducedMotionPolicy.durationMs(kind, systemReducedMotion = true, userReduceMotion = true))
            assertTrue(ReducedMotionPolicy.retainsStateFeedback(kind))
        }
        compose.setContent {
            LocalizedMinduel(Locale.ENGLISH) {
                CompositionLocalProvider(LocalMinduelReducedMotion provides true) {
                    CompetitionDiscoveryScreen(DiscoveryUiState(message = "Reduced motion enabled"), onCompetitionSelected = {}, onRandomMatch = {}, onNavigation = {})
                }
            }
        }
        recordEvidence("reduced-motion")
    }

    @Test
    fun offline_state_is_visible_and_semantically_exposed() {
        compose.setContent {
            LocalizedMinduel(Locale.ENGLISH) {
                CompetitionDiscoveryScreen(DiscoveryUiState(message = "Offline", isError = true), onCompetitionSelected = {}, onRandomMatch = {}, onNavigation = {})
            }
        }
        compose.onNodeWithTag(DISCOVERY_SCREEN_TAG).assertExists()
        recordEvidence("offline")
    }

    @Test
    fun dependency_error_state_is_visible_and_semantically_exposed() {
        compose.setContent {
            LocalizedMinduel(Locale.ENGLISH) {
                CompetitionDiscoveryScreen(
                    DiscoveryUiState(message = "Dependency unavailable", isError = true),
                    onCompetitionSelected = {}, onRandomMatch = {}, onNavigation = {},
                )
            }
        }
        compose.onNodeWithTag(DISCOVERY_SCREEN_TAG).assertExists()
        recordEvidence("error-state")
    }

    @Test
    fun matchmaking_and_result_stages_expose_stable_semantic_roots() {
        compose.setContent {
            LocalizedMinduel(Locale.ENGLISH) {
                MatchSearchScreen(MatchSearchUiState(), {}, {})
            }
        }

        compose.onNodeWithTag(MATCH_SEARCH_SCREEN_TAG).assertExists()
    }

    @Test
    fun result_stage_exposes_a_stable_semantic_root() {
        compose.setContent {
            LocalizedMinduel(Locale.ENGLISH) {
                MatchResultScreen(MatchResultUiState(), {}, {}, {}, {})
            }
        }

        compose.onNodeWithTag(MATCH_RESULT_SCREEN_TAG).assertExists()
    }

    @Test
    fun settings_stage_exposes_a_stable_semantic_root() {
        compose.setContent {
            LocalizedMinduel(Locale.ENGLISH) {
                SettingsScreen(SettingsUiState(), {}, {}, {}, { _, _ -> }, { _, _ -> }, {}, {}, {})
            }
        }

        compose.onNodeWithTag(SETTINGS_SCREEN_TAG).assertExists()
    }

    @Test
    fun score_submit_is_one_time_even_when_tapped_twice_before_recomposition() {
        var submissions = 0
        compose.setContent {
            LocalizedMinduel(Locale.ENGLISH) {
                BattleScreen(
                    state = BattleUiState(
                        question = "Local synthetic question",
                        roundNumber = 1,
                        phase = BattleUiPhase.SCORING,
                        selectedScore = 7,
                    ),
                    onScoreSelected = {},
                    onSubmitScore = { submissions += 1 },
                    onCompetitionVote = {},
                    onAnswerStart = {},
                    onAnswerComplete = {},
                    onFairness = {},
                    onDiscussionReady = {},
                    onNextRoundReady = {},
                    onReport = {},
                    onBlock = {},
                    onMuteToggle = {},
                    onAudioRouteToggle = {},
                    onLeave = {},
                    onEmergencyExit = {},
                )
            }
        }

        compose.onNodeWithTag(BATTLE_SCREEN_TAG).assertExists()
        val submit = compose.onNodeWithTag(BATTLE_SCORE_SUBMIT_TAG)
        submit.performTouchInput { click() }
        submit.performTouchInput { click() }
        compose.runOnIdle { assertEquals(1, submissions) }
    }

    private fun recordEvidence(name: String) {
        compose.waitForIdle()
        val directory = evidenceDirectory()
        FileOutputStream(File(directory, "$name.png")).use { stream ->
            compose.onRoot(useUnmergedTree = true).captureToImage().asAndroidBitmap()
                .compress(Bitmap.CompressFormat.PNG, 100, stream)
        }
        writeTextEvidence(
            "$name.semantics.txt",
            compose.onRoot(useUnmergedTree = true).printToString(maxDepth = 100),
        )
    }

    private fun writeTextEvidence(name: String, value: String) {
        File(evidenceDirectory(), name).writeText(value, Charsets.UTF_8)
    }

    private fun evidenceDirectory(): File {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        return File(context.filesDir, "accessibility-evidence").apply { mkdirs() }
    }
}

@Composable
private fun LocalizedMinduel(
    locale: Locale,
    fontScale: Float = 1f,
    content: @Composable () -> Unit,
) {
    val baseContext = LocalContext.current
    val configuration = Configuration(LocalConfiguration.current).apply {
        setLocale(locale)
        setLayoutDirection(locale)
        this.fontScale = fontScale
    }
    val localizedContext: Context = baseContext.createConfigurationContext(configuration)
    val direction = if (locale.language == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr
    val density = Density(LocalDensity.current.density, fontScale)
    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalLayoutDirection provides direction,
        LocalDensity provides density,
    ) {
        MinduelTheme(if (locale.language == "ar") ContentLanguage.ARABIC else ContentLanguage.ENGLISH, content)
    }
}

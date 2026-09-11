package com.minduel.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import com.minduel.core.designsystem.MinduelTheme
import com.minduel.core.model.ContentLanguage
import com.minduel.feature.assessment.AssessmentQuestionScreen
import com.minduel.feature.assessment.AssessmentQuestionUiState
import com.minduel.feature.auth.AuthenticationScreen
import com.minduel.feature.auth.AuthenticationUiState
import com.minduel.feature.battle.BattleScreen
import com.minduel.feature.battle.BattleUiPhase
import com.minduel.feature.battle.BattleUiState
import com.minduel.feature.discovery.CompetitionDiscoveryScreen
import com.minduel.feature.discovery.DiscoveryCompetition
import com.minduel.feature.discovery.DiscoveryUiState
import com.minduel.feature.history.HistoryFilter
import com.minduel.feature.history.HistoryItemUi
import com.minduel.feature.history.HistoryScreen
import com.minduel.feature.history.HistoryUiState

/** Deterministic benchmark host. This activity is absent from debug and release APKs. */
class PerformanceActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val route = intent.getStringExtra(EXTRA_ROUTE).orEmpty()
        setContent {
            MinduelTheme(ContentLanguage.ENGLISH) {
                Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
                    when (route) {
                        ROUTE_DISCOVERY -> CompetitionDiscoveryScreen(discoveryState(), {}, {}, {}, Modifier.fillMaxSize())
                        ROUTE_HISTORY -> HistoryScreen(historyState(), {}, {}, {}, {}, Modifier.fillMaxSize())
                        ROUTE_ASSESSMENT -> AssessmentQuestionScreen(
                        AssessmentQuestionUiState(
                            currentOrder = 57,
                            batchStartOrder = 57,
                            batchEndOrder = 64,
                            dimensionId = 15,
                            wording = "I enjoy examining a difficult idea from more than one perspective.",
                            optionA = "Not usually",
                            optionB = "Usually",
                        ),
                        {},
                        {},
                        Modifier.fillMaxSize(),
                    )
                        ROUTE_BATTLE -> BattleScreen(
                        state = BattleUiState(
                            ownAlias = "Minduel One",
                            ownRank = "Explorer",
                            opponentAlias = "Minduel Two",
                            opponentRank = "Challenger",
                            question = "Should public decisions prioritize long-term outcomes over immediate benefits?",
                            scoringGuidance = "Score the strength and clarity of the response.",
                            roundNumber = 2,
                            remaining = "01:12",
                            phase = BattleUiPhase.SCORING,
                            selectedScore = 7,
                            mediaConnection = "CONNECTED",
                            audioRoute = "SPEAKER",
                            mediaQuality = "GOOD",
                        ),
                        onScoreSelected = {},
                        onSubmitScore = {},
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
                        modifier = Modifier.fillMaxSize(),
                    )
                        else -> AuthenticationScreen(AuthenticationUiState(), {}, {}, {}, {}, {}, {}, {}, {}, {}, Modifier.fillMaxSize())
                    }
                }
            }
        }
    }

    private fun discoveryState(): DiscoveryUiState = DiscoveryUiState(
        items = List(48) { index ->
            DiscoveryCompetition(
                competitionId = "competition-$index",
                competitionVersionId = "competition-version-$index",
                title = "Competition ${index + 1}",
                summary = "A representative conversation topic for performance measurement.",
                category = listOf("society", "science", "culture", "technology")[index % 4],
                difficulty = listOf("EASY", "MEDIUM", "HARD")[index % 3],
                warnings = emptyList(),
            )
        },
        activityBucket = "MEDIUM",
    )

    private fun historyState(): HistoryUiState = HistoryUiState(
        items = List(80) { index ->
            HistoryItemUi(
                battleId = "battle-$index",
                date = "2026-09-${(index % 28) + 1}",
                competition = "Representative competition ${(index % 12) + 1}",
                opponentAlias = "Opponent ${index + 1}",
                outcome = HistoryFilter.entries[index % HistoryFilter.entries.size],
                rawScore = 60.0 + index % 35,
                adjustedScore = 58.0 + index % 38,
                experience = 10 + index % 20,
            )
        },
        nextCursor = "next-page",
    )

    companion object {
        const val EXTRA_ROUTE = "com.minduel.app.performance.ROUTE"
        const val ROUTE_DISCOVERY = "discovery"
        const val ROUTE_HISTORY = "history"
        const val ROUTE_ASSESSMENT = "assessment"
        const val ROUTE_BATTLE = "battle"
    }
}

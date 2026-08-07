package com.minduel.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.minduel.core.designsystem.MinduelPalette
import com.minduel.core.designsystem.MinduelTheme
import com.minduel.core.designsystem.R as DesignSystemR
import com.minduel.core.model.ContentLanguage
import com.minduel.feature.language.LanguageSelectionScreen
import com.minduel.feature.auth.AuthenticationScreen
import com.minduel.feature.auth.R as AuthR
import com.minduel.feature.consent.ConsentScreen
import com.minduel.feature.consent.R as ConsentR
import com.minduel.feature.onboarding.OnboardingScreen
import com.minduel.feature.startup.LoadingScreen
import com.minduel.feature.profile.ProfileSetupScreen
import com.minduel.feature.profile.R as ProfileR
import com.minduel.feature.assessment.AssessmentIntroScreen
import com.minduel.feature.assessment.AssessmentQuestionScreen
import com.minduel.feature.assessment.AssessmentResultsScreen
import com.minduel.feature.assessment.R as AssessmentR
import com.minduel.feature.discovery.CompetitionDetailsScreen
import com.minduel.feature.discovery.CompetitionDiscoveryScreen
import com.minduel.feature.discovery.R as DiscoveryR
import com.minduel.feature.matchmaking.MatchPreviewScreen
import com.minduel.feature.matchmaking.MatchSearchScreen
import com.minduel.feature.matchmaking.RandomMatchScreen
import com.minduel.feature.matching.R as MatchmakingR
import com.minduel.feature.battle.BattleScreen
import com.minduel.feature.battle.MatchResultScreen
import com.minduel.feature.battle.ReconnectingScreen
import com.minduel.feature.battle.MatchResultUiState
import com.minduel.feature.battle.R as BattleR
import com.minduel.feature.profile.ProfileOverviewScreen
import com.minduel.feature.profile.FriendsScreen
import com.minduel.feature.profile.FriendProfileScreen
import com.minduel.feature.settings.SettingsScreen
import com.minduel.feature.settings.R as SettingsR
import com.minduel.feature.privacy.PrivacyDataScreen
import com.minduel.feature.privacy.R as PrivacyR
import com.minduel.feature.history.HistoryScreen
import com.minduel.feature.history.R as HistoryR
import com.minduel.feature.safety.ReportScreen
import com.minduel.feature.safety.AppealScreen
import com.minduel.feature.safety.R as SafetyR

const val MINDUEL_APP_ROOT_TAG = "minduel-app-root"

@Composable
@Suppress("CyclomaticComplexMethod", "LongMethod") // Root navigation intentionally renders every app stage.
fun MinduelApp() {
    val viewModel: MinduelAppViewModel = viewModel()
    val state: MinduelAppState by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val microphoneLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.setMicrophoneGranted(granted)
    }

    LaunchedEffect(state.stage, state.selectedLanguage) {
        if (state.stage !in setOf(MinduelStage.LOADING, MinduelStage.LANGUAGE)) {
            MinduelLocaleController.apply(context, state.selectedLanguage)
        }
    }

    MinduelTheme(language = state.selectedLanguage) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MinduelPalette.Background,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(MINDUEL_APP_ROOT_TAG),
            ) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (
                        state.stage !in setOf(MinduelStage.LOADING, MinduelStage.LANGUAGE) &&
                        state.selectedLanguage == ContentLanguage.ARABIC
                    ) {
                        LayoutDirection.Rtl
                    } else {
                        LayoutDirection.Ltr
                    },
                ) {
                    when (state.stage) {
                        MinduelStage.LOADING -> LoadingScreen(
                            languageLabel = stringResource(
                                if (state.selectedLanguage == ContentLanguage.ARABIC) {
                                    DesignSystemR.string.label_language_arabic
                                } else {
                                    DesignSystemR.string.label_language_english
                                },
                            ),
                            onLanguageClick = viewModel::toggleProvisionalLanguage,
                            onLearnMore = viewModel::showOnboarding,
                        )

                        MinduelStage.LANGUAGE -> LanguageSelectionScreen(
                            selectedLanguage = state.selectedLanguage,
                            onLanguageSelected = viewModel::selectLanguage,
                            onContinue = viewModel::confirmLanguage,
                        )

                        MinduelStage.ONBOARDING -> OnboardingScreen(
                            onContinue = viewModel::acknowledgeOnboarding,
                        )

                        MinduelStage.CONSENT -> ConsentScreen(
                            selection = state.consentSelection,
                            policiesLoading = state.policiesLoading,
                            microphoneGranted = state.microphoneGranted || ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
                            submitting = state.consentSubmitting,
                            errorMessage = when (state.message) {
                                AppMessage.REQUIRED_CONSENT -> stringResource(ConsentR.string.consent_required_error)
                                AppMessage.POLICIES_UNAVAILABLE -> stringResource(ConsentR.string.consent_policies_unavailable)
                                else -> null
                            },
                            onToggle = viewModel::toggleConsent,
                            onSelectAll = viewModel::selectAllConsents,
                            onMicrophoneRequest = { microphoneLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                            onContinue = viewModel::continueFromConsent,
                        )

                        MinduelStage.AUTHENTICATION -> AuthenticationScreen(
                            state = state.authentication.copy(
                                message = appMessage(state.message),
                                isError = state.message in setOf(
                                    AppMessage.EMAIL_INVALID,
                                    AppMessage.TOKEN_REQUIRED,
                                    AppMessage.ALIAS_INVALID,
                                    AppMessage.PROVIDER_UNAVAILABLE,
                                    AppMessage.AUTHENTICATION_FAILED,
                                ),
                            ),
                            onModeChange = viewModel::changeAuthenticationMode,
                            onAliasChange = viewModel::changeAlias,
                            onEmailChange = viewModel::changeEmail,
                            onTokenChange = viewModel::changeToken,
                            onSendLink = viewModel::requestMagicLink,
                            onSubmit = viewModel::submitAuthentication,
                            onGoogle = viewModel::providerConfigurationRequired,
                            onPasskey = viewModel::providerConfigurationRequired,
                        )

                        MinduelStage.PROFILE_SETUP -> ProfileSetupScreen(
                            state = state.profileSetup.copy(
                                message = when (state.message) {
                                    AppMessage.PROFILE_REQUIRED -> stringResource(ProfileR.string.profile_required)
                                    AppMessage.PROFILE_SAVE_FAILED -> stringResource(ProfileR.string.profile_save_failed)
                                    else -> null
                                },
                                isError = state.message in setOf(AppMessage.PROFILE_REQUIRED, AppMessage.PROFILE_SAVE_FAILED),
                            ),
                            onAliasChange = viewModel::changeProfileAlias,
                            onAvatarSelected = viewModel::selectAvatar,
                            onCataloguePageChange = viewModel::changeAvatarCataloguePage,
                            onBack = viewModel::backToAuthentication,
                            onContinue = viewModel::savePublicIdentity,
                        )

                        MinduelStage.ASSESSMENT_INTRO -> AssessmentIntroScreen(
                            state = state.assessmentIntro.copy(
                                message = when (state.message) {
                                    AppMessage.ASSESSMENT_READY -> stringResource(AssessmentR.string.assessment_ready)
                                    AppMessage.ASSESSMENT_UNAVAILABLE -> stringResource(AssessmentR.string.assessment_unavailable)
                                    else -> null
                                },
                                isError = state.message == AppMessage.ASSESSMENT_UNAVAILABLE,
                            ),
                            onStart = viewModel::startAssessment,
                        )

                        MinduelStage.ASSESSMENT_QUESTION -> AssessmentQuestionScreen(
                            state = state.assessmentQuestion.copy(
                                message = when (state.message) {
                                    AppMessage.ASSESSMENT_ANSWER_FAILED -> stringResource(AssessmentR.string.assessment_answer_failed)
                                    else -> null
                                },
                                isError = state.message == AppMessage.ASSESSMENT_ANSWER_FAILED,
                            ),
                            onBack = viewModel::backFromAssessmentQuestion,
                            onAnswer = viewModel::answerAssessment,
                        )

                        MinduelStage.ASSESSMENT_RESULTS -> AssessmentResultsScreen(
                            state = state.affinityResults.copy(
                                message = when (state.message) {
                                    AppMessage.ASSESSMENT_SUMMARY_FAILED -> stringResource(AssessmentR.string.assessment_summary_failed)
                                    else -> null
                                },
                                isError = state.message == AppMessage.ASSESSMENT_SUMMARY_FAILED,
                            ),
                            onBack = viewModel::backToAssessmentIntro,
                            onContinue = viewModel::showDiscovery,
                        )

                        MinduelStage.DISCOVERY -> CompetitionDiscoveryScreen(
                            state = state.discovery.copy(
                                message = when (state.message) {
                                    AppMessage.DISCOVERY_FAILED -> stringResource(DiscoveryR.string.discovery_failed)
                                    AppMessage.QUEUE_JOINED -> stringResource(DiscoveryR.string.competition_joined)
                                    AppMessage.QUEUE_JOIN_FAILED -> stringResource(DiscoveryR.string.competition_join_failed)
                                    else -> null
                                },
                                isError = state.message in setOf(AppMessage.DISCOVERY_FAILED, AppMessage.QUEUE_JOIN_FAILED),
                            ),
                            onCompetitionSelected = viewModel::openCompetition,
                            onRandomMatch = viewModel::joinRandomQueue,
                            onNavigation = viewModel::navigateMain,
                        )

                        MinduelStage.COMPETITION_DETAILS -> CompetitionDetailsScreen(
                            state = state.competitionDetails.copy(
                                message = when (state.message) {
                                    AppMessage.DISCOVERY_FAILED -> stringResource(DiscoveryR.string.discovery_failed)
                                    AppMessage.QUEUE_JOINED -> stringResource(DiscoveryR.string.competition_joined)
                                    AppMessage.QUEUE_JOIN_FAILED -> stringResource(DiscoveryR.string.competition_join_failed)
                                    AppMessage.COMPETITION_NOT_JOINABLE -> stringResource(DiscoveryR.string.competition_not_joinable)
                                    else -> null
                                },
                                isError = state.message in setOf(AppMessage.DISCOVERY_FAILED, AppMessage.QUEUE_JOIN_FAILED, AppMessage.COMPETITION_NOT_JOINABLE),
                            ),
                            onBack = viewModel::backToDiscovery,
                            onJoin = viewModel::joinCompetitionQueue,
                            onRandomMatch = viewModel::joinRandomQueue,
                            onNavigation = viewModel::navigateMain,
                        )

                        MinduelStage.MATCH_SEARCH -> MatchSearchScreen(
                            state = state.matchSearch.copy(
                                message = when (state.message) {
                                    AppMessage.QUEUE_CANCEL_FAILED -> stringResource(MatchmakingR.string.match_cancel_failed)
                                    else -> null
                                },
                            ),
                            onBack = viewModel::cancelMatchSearch,
                            onCancel = viewModel::cancelMatchSearch,
                        )

                        MinduelStage.RANDOM_MATCH -> RandomMatchScreen(
                            state = state.randomMatch.copy(
                                message = when (state.message) {
                                    AppMessage.QUEUE_CANCEL_FAILED -> stringResource(MatchmakingR.string.match_cancel_failed)
                                    else -> null
                                },
                            ),
                            onBack = viewModel::cancelMatchSearch,
                            onMatchingConsent = viewModel::setRandomMatchingConsent,
                            onStop = viewModel::cancelMatchSearch,
                            onTestMicrophone = { microphoneLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                            onManageBoundaries = viewModel::showProfile,
                            onNavigation = viewModel::navigateMain,
                        )

                        MinduelStage.MATCH_PREVIEW -> MatchPreviewScreen(
                            state = state.matchPreview.copy(
                                message = when (state.message) {
                                    AppMessage.MATCH_RESPONSE_FAILED -> stringResource(MatchmakingR.string.match_response_failed)
                                    else -> null
                                },
                            ),
                            onBack = viewModel::rejectMatch,
                            onReject = viewModel::rejectMatch,
                            onAccept = viewModel::acceptMatch,
                        )

                        MinduelStage.RECONNECTING -> ReconnectingScreen(
                            state = state.reconnecting.copy(
                                message = when (state.message) {
                                    AppMessage.BATTLE_RESTORE_FAILED -> stringResource(BattleR.string.battle_restore_failed)
                                    else -> null
                                },
                            ),
                            onBack = viewModel::leaveBattleForMainScreen,
                            onRetry = viewModel::retryBattleConnection,
                            onMainScreen = viewModel::leaveBattleForMainScreen,
                        )

                        MinduelStage.BATTLE -> BattleScreen(
                            state = state.battle.copy(
                                message = when (state.message) {
                                    AppMessage.SCORE_SUBMIT_FAILED -> stringResource(BattleR.string.battle_score_failed)
                                    else -> null
                                },
                            ),
                            onScoreSelected = viewModel::selectBattleScore,
                            onSubmitScore = viewModel::submitBattleScore,
                            onReport = viewModel::showFriendReport,
                            onBlock = viewModel::showSafetyAction,
                            onMuteToggle = viewModel::toggleBattleMute,
                            onAddFriend = viewModel::showSafetyAction,
                            onLeave = viewModel::leaveBattleForMainScreen,
                        )

                        MinduelStage.MATCH_RESULT -> MatchResultScreen(
                            state = state.matchResult,
                            onBack = viewModel::showDiscovery,
                            onShare = { shareResult(context, state.matchResult) },
                            onRematch = viewModel::joinRandomQueue,
                            onHome = viewModel::showDiscovery,
                        )

                        MinduelStage.PROFILE -> ProfileOverviewScreen(
                            state = state.profileOverview.copy(
                                message = when (state.message) {
                                    AppMessage.PROFILE_LOAD_FAILED -> stringResource(ProfileR.string.profile_load_failed)
                                    AppMessage.PROFILE_UPDATE_FAILED -> stringResource(ProfileR.string.profile_update_failed)
                                    else -> null
                                },
                            ),
                            onBack = viewModel::showDiscovery,
                            onEditAlias = viewModel::editProfileAlias,
                            onVisibilityChange = viewModel::setProfileVisibility,
                            onUseInterestsForMatching = viewModel::setProfileInterestsForMatching,
                            onDestination = viewModel::showProfileDestination,
                            onNavigation = viewModel::navigateMain,
                            onRetry = viewModel::showProfile,
                        )

                        MinduelStage.SETTINGS -> SettingsScreen(
                            state = state.settings.copy(
                                message = if (state.message == AppMessage.FEATURE_UNAVAILABLE) stringResource(SettingsR.string.settings_feature_unavailable) else null,
                            ),
                            onBack = viewModel::showProfile,
                            onDestination = viewModel::showSettingsDestination,
                            onLegal = { viewModel.showFeatureUnavailable() },
                            onNavigation = viewModel::navigateMain,
                        )

                        MinduelStage.PRIVACY -> PrivacyDataScreen(
                            state = state.privacy.copy(
                                message = when (state.message) {
                                    AppMessage.PRIVACY_ACTION_FAILED -> stringResource(PrivacyR.string.privacy_action_failed)
                                    AppMessage.PRIVACY_ACTION_COMPLETE -> stringResource(PrivacyR.string.privacy_action_complete)
                                    AppMessage.FEATURE_UNAVAILABLE -> stringResource(PrivacyR.string.privacy_feature_unavailable)
                                    else -> null
                                },
                            ),
                            onBack = viewModel::showProfile,
                            onMatchingChanged = viewModel::setPrivacyMatching,
                            onAnalyticsChanged = viewModel::setPrivacyAnalytics,
                            onShowExport = viewModel::showPrivacyExport,
                            onShowDeletion = viewModel::showPrivacyDeletion,
                            onDismissDialog = viewModel::dismissPrivacyDialog,
                            onRecentAuthenticationChanged = viewModel::changePrivacyToken,
                            onRequestExport = viewModel::requestPrivacyExport,
                            onRequestDeletion = viewModel::requestAccountDeletion,
                            onRetry = viewModel::showPrivacy,
                        )

                        MinduelStage.HISTORY -> HistoryScreen(
                            state = state.history.copy(
                                message = if (state.message == AppMessage.HISTORY_LOAD_FAILED) stringResource(HistoryR.string.history_load_failed) else null,
                            ),
                            onFilter = viewModel::setHistoryFilter,
                            onBattle = viewModel::openHistoryBattle,
                            onRefresh = { viewModel.showHistory() },
                            onNavigation = viewModel::navigateMain,
                        )

                        MinduelStage.FRIENDS -> FriendsScreen(
                            state = state.friends,
                            onBack = viewModel::showDiscovery,
                            onTabSelected = viewModel::setFriendsTab,
                            onFriendSelected = viewModel::openFriend,
                            onChallenge = { viewModel.showFeatureUnavailable() },
                            onRetry = viewModel::showFriends,
                            onNavigation = viewModel::navigateMain,
                        )

                        MinduelStage.FRIEND_PROFILE -> FriendProfileScreen(
                            state = state.friendProfile,
                            onBack = viewModel::showFriends,
                            onMenuToggle = viewModel::toggleFriendMenu,
                            onReport = viewModel::showSafetyAction,
                            onBlock = viewModel::showFeatureUnavailable,
                            onRemove = viewModel::showFeatureUnavailable,
                            onChallenge = viewModel::showFeatureUnavailable,
                            onChooseCompetition = viewModel::showDiscovery,
                        )

                        MinduelStage.REPORT -> ReportScreen(
                            state = state.report.copy(
                                message = when (state.message) {
                                    AppMessage.REPORT_SUBMITTED -> stringResource(SafetyR.string.report_submitted_message)
                                    AppMessage.REPORT_SUBMIT_FAILED -> stringResource(SafetyR.string.report_failed_message)
                                    else -> null
                                },
                            ),
                            onClose = viewModel::closeOverlay,
                            onViewBattle = viewModel::closeOverlay,
                            onReason = viewModel::selectReportReason,
                            onNote = viewModel::changeReportNote,
                            onBlockChanged = viewModel::setReportBlock,
                            onSubmit = viewModel::submitReport,
                        )

                        MinduelStage.APPEAL -> AppealScreen(
                            state = state.appeal.copy(
                                message = when (state.message) {
                                    AppMessage.APPEAL_SUBMITTED -> stringResource(SafetyR.string.appeal_submitted_message)
                                    AppMessage.APPEAL_SUBMIT_FAILED -> stringResource(SafetyR.string.appeal_failed_message)
                                    else -> null
                                },
                            ),
                            onBack = viewModel::showProfile,
                            onStatement = viewModel::changeAppealStatement,
                            onSubmit = viewModel::submitAppeal,
                            onSaveDraft = viewModel::saveAppealDraft,
                            onSupport = viewModel::showFeatureUnavailable,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun appMessage(message: AppMessage?): String? = when (message) {
    AppMessage.EMAIL_INVALID -> stringResource(AuthR.string.auth_email_invalid)
    AppMessage.TOKEN_REQUIRED -> stringResource(AuthR.string.auth_token_required)
    AppMessage.ALIAS_INVALID -> stringResource(AuthR.string.auth_alias_invalid)
    AppMessage.LINK_SENT -> stringResource(AuthR.string.auth_link_sent)
    AppMessage.PROVIDER_UNAVAILABLE -> stringResource(AuthR.string.auth_provider_unavailable)
    AppMessage.AUTHENTICATION_FAILED -> stringResource(AuthR.string.auth_failed)
    AppMessage.AUTHENTICATED -> stringResource(AuthR.string.auth_complete)
    else -> null
}

private fun shareResult(context: Context, state: MatchResultUiState) {
    val ownScore = state.ownAdjustedScore ?: return
    val opponentScore = state.opponentAdjustedScore ?: return
    val text = context.getString(
        BattleR.string.result_share_text,
        state.ownAlias,
        state.opponentAlias,
        ownScore.toString(),
        opponentScore.toString(),
    )
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, context.getString(BattleR.string.result_share)))
}

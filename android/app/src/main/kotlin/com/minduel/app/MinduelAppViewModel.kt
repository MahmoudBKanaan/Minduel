package com.minduel.app

import com.minduel.feature.auth.withEmailCodeChallenge

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Patterns
import androidx.core.content.ContextCompat
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.NavKey
import com.minduel.api.generated.AcceptMatchDecision
import com.minduel.api.generated.AffinitySummaryLanguage
import com.minduel.api.generated.AssessmentItem
import com.minduel.api.generated.AssessmentLanguage
import com.minduel.api.generated.BattleSnapshotState
import com.minduel.api.generated.BlockContextType
import com.minduel.api.generated.CompleteAssessmentRequest
import com.minduel.api.generated.ConsentLanguage
import com.minduel.api.generated.ConsentRecordDecision
import com.minduel.api.generated.ConsentRecordDecision.WITHDRAW
import com.minduel.api.generated.CreateAppealRequest
import com.minduel.api.generated.CreateBlockRequest
import com.minduel.api.generated.CreateReportRequest
import com.minduel.api.generated.GetMediaGrantRequest
import com.minduel.api.generated.JoinCompetitionQueueRequest
import com.minduel.api.generated.JoinRandomQueueRequest
import com.minduel.api.generated.MagicLinkLanguage
import com.minduel.api.generated.MagicLinkRedeemRequest
import com.minduel.api.generated.MagicLinkRequestRequest
import com.minduel.api.generated.PatchNotificationPreferencesRequest
import com.minduel.api.generated.PatchProfileRequest
import com.minduel.api.generated.PolicyLanguage
import com.minduel.api.generated.ProfileMatchingUsePatch
import com.minduel.api.generated.ProfileVisibilityPatch
import com.minduel.api.generated.ProviderLoginLanguage
import com.minduel.api.generated.ProviderLoginOnboardingState
import com.minduel.api.generated.ProviderLoginProvider
import com.minduel.api.generated.ProviderLoginRequest
import com.minduel.api.generated.RecordConsentRequest
import com.minduel.api.generated.ReportContextType
import com.minduel.api.generated.RequestDeletionRequest
import com.minduel.api.generated.RequestExportRequest
import com.minduel.api.generated.SaveAssessmentResponseRequest
import com.minduel.app.architecture.AccountUseCases
import com.minduel.app.architecture.AssessmentUseCases
import com.minduel.app.architecture.IdentityUseCases
import com.minduel.app.architecture.MatchingUseCases
import com.minduel.app.architecture.SessionRecoveryPolicy
import com.minduel.app.architecture.StartupUseCases
import com.minduel.core.datastore.AccessibilityPreferences
import com.minduel.core.datastore.MinduelPreferences
import com.minduel.core.designsystem.MinduelNavigationItem
import com.minduel.core.media.BattleMediaClientFactory
import com.minduel.core.media.BattleMediaGrant
import com.minduel.core.media.LiveKitBattleMediaClient
import com.minduel.core.media.MediaConnectionState
import com.minduel.core.model.ContentLanguage
import com.minduel.core.model.LocalizedTextPolicy
import com.minduel.core.network.ActivePolicy
import com.minduel.core.network.EmailAccountRequest
import com.minduel.core.network.NetworkFailureKind
import com.minduel.core.network.NetworkFailureMapper
import com.minduel.core.realtime.MinduelRealtimeClient
import com.minduel.core.realtime.RealtimeConnectionState
import com.minduel.core.realtime.RealtimeEnvelope
import com.minduel.core.realtime.RealtimeFeatureReducer
import com.minduel.core.realtime.RealtimeFeatureState
import com.minduel.core.realtime.command.AnswerCompletedCommand
import com.minduel.core.realtime.command.AnswerStartedCommand
import com.minduel.core.realtime.command.CompetitionVoteCommand
import com.minduel.core.realtime.command.DiscussionReadyCommand
import com.minduel.core.realtime.command.FairnessResponse
import com.minduel.core.realtime.command.LeaveBattleCommand
import com.minduel.core.realtime.command.LeaveBattleReason
import com.minduel.core.realtime.command.NextRoundReadyCommand
import com.minduel.core.realtime.command.SubmitFairnessResponseCommand
import com.minduel.core.realtime.command.SubmitPeerScoreCommand
import com.minduel.core.realtime.event.AnswerCompletedEvent
import com.minduel.core.realtime.event.AnswerTurnStartedEvent
import com.minduel.core.realtime.event.BattleResultReadyEvent
import com.minduel.core.realtime.event.BothScoresLockedEvent
import com.minduel.core.realtime.event.CompetitionOptionsEvent
import com.minduel.core.realtime.event.CompetitionSelectedEvent
import com.minduel.core.realtime.event.FairnessResponseAcceptedEvent
import com.minduel.core.realtime.event.MatchFoundEvent
import com.minduel.core.realtime.event.MatchReleasedEvent
import com.minduel.core.realtime.event.MediaGrantReadyEvent
import com.minduel.core.realtime.event.PeerScoreAcceptedEvent
import com.minduel.core.realtime.event.QueueJoinedEvent
import com.minduel.core.realtime.event.RoundCompletedEvent
import com.minduel.core.realtime.event.RoundDiscussionStartedEvent
import com.minduel.core.realtime.event.RoundStartedEvent
import com.minduel.core.realtime.event.ScoresRevealedEvent
import com.minduel.core.realtime.event.StateSnapshotEvent
import com.minduel.core.security.LoginCredentialVault
import com.minduel.core.security.SessionTokens
import com.minduel.core.security.SessionVault
import com.minduel.core.security.StoredLoginCredentials
import com.minduel.feature.assessment.AffinityResultsUiState
import com.minduel.feature.assessment.AffinitySummaryItem
import com.minduel.feature.assessment.AssessmentIntroUiState
import com.minduel.feature.assessment.AssessmentAnswer
import com.minduel.feature.assessment.AssessmentNavigation
import com.minduel.feature.assessment.AssessmentQuestionUiState
import com.minduel.feature.auth.AccountAgeBand
import com.minduel.feature.auth.AccountSex
import com.minduel.feature.auth.AccountValidation
import com.minduel.feature.auth.AccountValidationError
import com.minduel.feature.auth.AuthenticationFailureMessage
import com.minduel.feature.auth.AuthenticationMode
import com.minduel.feature.auth.AuthenticationUiState
import com.minduel.feature.auth.ExternalCredentialAdapter
import com.minduel.feature.auth.ExternalCredentialKind
import com.minduel.feature.battle.BattleUiPhase
import com.minduel.feature.battle.BattleUiState
import com.minduel.feature.battle.CompetitionChoiceUi
import com.minduel.feature.battle.MatchOutcome
import com.minduel.feature.battle.MatchResultUiState
import com.minduel.feature.battle.ReconnectingUiState
import com.minduel.feature.consent.ConsentChoice
import com.minduel.feature.consent.ConsentSelection
import com.minduel.feature.discovery.CompetitionDetailsUiState
import com.minduel.feature.discovery.DiscoveryCompetition
import com.minduel.feature.discovery.DiscoveryUiState
import com.minduel.feature.history.HistoryFilter
import com.minduel.feature.history.HistoryItemUi
import com.minduel.feature.history.HistoryUiState
import com.minduel.feature.matchmaking.MatchPreviewUiState
import com.minduel.feature.matchmaking.MatchSearchUiState
import com.minduel.feature.matchmaking.NetworkQuality
import com.minduel.feature.matchmaking.RandomMatchUiState
import com.minduel.feature.privacy.PrivacyDataUiState
import com.minduel.feature.profile.FriendProfileUiState
import com.minduel.feature.profile.FriendsTab
import com.minduel.feature.profile.FriendsUiState
import com.minduel.feature.profile.ProfileDestination
import com.minduel.feature.profile.ProfileAliasAvailability
import com.minduel.feature.profile.ProfileField
import com.minduel.feature.profile.ProfileOverviewUiState
import com.minduel.feature.profile.ProfileSetupUiState
import com.minduel.feature.safety.AppealUiState
import com.minduel.feature.safety.ReportReason
import com.minduel.feature.safety.ReportUiState
import com.minduel.feature.settings.SessionRiskUi
import com.minduel.feature.settings.SessionUi
import com.minduel.feature.settings.SettingsDestination
import com.minduel.feature.settings.SettingsUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import java.time.OffsetDateTime
import java.util.UUID
import javax.inject.Inject
import com.minduel.feature.auth.R as AccountR

@Serializable
internal enum class MinduelStage : NavKey {
    LOADING,
    MAINTENANCE,
    REQUIRED_UPDATE,
    LANGUAGE,
    ONBOARDING,
    CONSENT,
    AUTHENTICATION,
    PROFILE_SETUP,
    ASSESSMENT_INTRO,
    ASSESSMENT_QUESTION,
    ASSESSMENT_RESULTS,
    ASSESSMENT_BATCH_COMPLETE,
    DISCOVERY,
    COMPETITION_DETAILS,
    MATCH_SEARCH,
    RANDOM_MATCH,
    MATCH_PREVIEW,
    RECONNECTING,
    BATTLE,
    MATCH_RESULT,
    PROFILE,
    SETTINGS,
    PRIVACY,
    HISTORY,
    FRIENDS,
    FRIEND_PROFILE,
    REPORT,
    APPEAL,
}

internal enum class AppMessage {
    POLICIES_UNAVAILABLE,
    REQUIRED_CONSENT,
    EMAIL_INVALID,
    TOKEN_REQUIRED,
    ALIAS_INVALID,
    LINK_SENT,
    PROVIDER_UNAVAILABLE,
    AUTHENTICATION_FAILED,
    AUTHENTICATED,
    PROFILE_REQUIRED,
    PROFILE_SAVE_FAILED,
    ASSESSMENT_READY,
    ASSESSMENT_UNAVAILABLE,
    ASSESSMENT_ANSWER_FAILED,
    ASSESSMENT_SUMMARY_FAILED,
    DISCOVERY_FAILED,
    QUEUE_JOINED,
    QUEUE_JOIN_FAILED,
    COMPETITION_NOT_JOINABLE,
    QUEUE_CANCEL_FAILED,
    MATCH_RESPONSE_FAILED,
    BATTLE_RESTORE_FAILED,
    SCORE_SUBMIT_FAILED,
    PROFILE_LOAD_FAILED,
    PROFILE_UPDATE_FAILED,
    PRIVACY_ACTION_FAILED,
    PRIVACY_ACTION_COMPLETE,
    HISTORY_LOAD_FAILED,
    REPORT_SUBMIT_FAILED,
    REPORT_SUBMITTED,
    APPEAL_SUBMIT_FAILED,
    APPEAL_SUBMITTED,
    FEATURE_UNAVAILABLE,
    MICROPHONE_PERMISSION_DENIED,
}

@Immutable
internal data class MinduelAppState(
    val stage: MinduelStage = MinduelStage.LOADING,
    val selectedLanguage: ContentLanguage = ContentLanguage.ENGLISH,
    val backendReady: Boolean = false,
    val onboardingAcknowledged: Boolean = false,
    val consentSelection: ConsentSelection = ConsentSelection(),
    val policies: List<ActivePolicy> = emptyList(),
    val policiesLoading: Boolean = false,
    val microphoneGranted: Boolean = false,
    val consentSubmitting: Boolean = false,
    val authentication: AuthenticationUiState = AuthenticationUiState(),
    val profileSetup: ProfileSetupUiState = ProfileSetupUiState(),
    val assessmentIntro: AssessmentIntroUiState = AssessmentIntroUiState(),
    val assessmentQuestion: AssessmentQuestionUiState = AssessmentQuestionUiState(),
    val affinityResults: AffinityResultsUiState = AffinityResultsUiState(),
    val discovery: DiscoveryUiState = DiscoveryUiState(),
    val competitionDetails: CompetitionDetailsUiState = CompetitionDetailsUiState(),
    val matchSearch: MatchSearchUiState = MatchSearchUiState(),
    val randomMatch: RandomMatchUiState = RandomMatchUiState(),
    val matchPreview: MatchPreviewUiState = MatchPreviewUiState(),
    val reconnecting: ReconnectingUiState = ReconnectingUiState(),
    val battle: BattleUiState = BattleUiState(),
    val matchResult: MatchResultUiState = MatchResultUiState(),
    val profileOverview: ProfileOverviewUiState = ProfileOverviewUiState(),
    val settings: SettingsUiState = SettingsUiState(),
    val privacy: PrivacyDataUiState = PrivacyDataUiState(),
    val history: HistoryUiState = HistoryUiState(),
    val friends: FriendsUiState = FriendsUiState(),
    val friendProfile: FriendProfileUiState = FriendProfileUiState(),
    val report: ReportUiState = ReportUiState(),
    val appeal: AppealUiState = AppealUiState(),
    val activeQueueMembershipId: String? = null,
    val activeMatchId: String? = null,
    val activeBattleId: String? = null,
    val activeSequence: Long = 0,
    val activeAnswerTurnId: String? = null,
    val pendingRealtimeCommand: String? = null,
    val activeOpponentParticipantId: String? = null,
    val activeOpponentAvatarId: String? = null,
    val editingExistingProfile: Boolean = false,
    val changingLanguageFromSettings: Boolean = false,
    val assessmentVersionId: String? = null,
    val assessmentItems: List<AssessmentItem> = emptyList(),
    val assessmentIndex: Int = 0,
    val assessmentRevision: Long = 0,
    val assessmentAnswers: Map<String, Int> = emptyMap(),
    val realtime: RealtimeFeatureState = RealtimeFeatureState(),
    val message: AppMessage? = null,
    val failureKind: NetworkFailureKind? = null,
    val reduceMotion: Boolean = false,
    val fontScale: Float = 1f,
)

@Immutable
internal data class MinduelShellState(
    val stage: MinduelStage = MinduelStage.LOADING,
    val selectedLanguage: ContentLanguage = ContentLanguage.ENGLISH,
    val reduceMotion: Boolean = false,
    val fontScale: Float = 1f,
    val failureKind: NetworkFailureKind? = null,
)

private fun MinduelAppState.toShellState(): MinduelShellState = MinduelShellState(
    stage = stage,
    selectedLanguage = selectedLanguage,
    reduceMotion = reduceMotion,
    fontScale = fontScale,
    failureKind = failureKind,
)

/** Keeps inactive-feature updates from invalidating the currently composed destination. */
private fun MinduelAppState.forRoute(route: MinduelStage): MinduelAppState {
    val common = MinduelAppState(
        stage = route,
        selectedLanguage = selectedLanguage,
        backendReady = backendReady,
        onboardingAcknowledged = onboardingAcknowledged,
        message = message,
        failureKind = failureKind,
        reduceMotion = reduceMotion,
        fontScale = fontScale,
    )
    return when (route) {
        MinduelStage.CONSENT -> common.copy(
            consentSelection = consentSelection,
            policies = policies,
            policiesLoading = policiesLoading,
            microphoneGranted = microphoneGranted,
            consentSubmitting = consentSubmitting,
        )
        MinduelStage.AUTHENTICATION -> common.copy(authentication = authentication)
        MinduelStage.PROFILE_SETUP -> common.copy(
            profileSetup = profileSetup,
            profileOverview = profileOverview,
            editingExistingProfile = editingExistingProfile,
        )
        MinduelStage.ASSESSMENT_INTRO,
        MinduelStage.ASSESSMENT_BATCH_COMPLETE,
        -> common.copy(assessmentIntro = assessmentIntro)
        MinduelStage.ASSESSMENT_QUESTION -> common.copy(assessmentQuestion = assessmentQuestion)
        MinduelStage.ASSESSMENT_RESULTS -> common.copy(affinityResults = affinityResults)
        MinduelStage.DISCOVERY -> common.copy(discovery = discovery)
        MinduelStage.COMPETITION_DETAILS -> common.copy(competitionDetails = competitionDetails)
        MinduelStage.MATCH_SEARCH -> common.copy(matchSearch = matchSearch)
        MinduelStage.RANDOM_MATCH -> common.copy(randomMatch = randomMatch)
        MinduelStage.MATCH_PREVIEW -> common.copy(matchPreview = matchPreview)
        MinduelStage.RECONNECTING -> common.copy(reconnecting = reconnecting)
        MinduelStage.BATTLE -> common.copy(battle = battle)
        MinduelStage.MATCH_RESULT -> common.copy(matchResult = matchResult)
        MinduelStage.PROFILE -> common.copy(profileOverview = profileOverview)
        MinduelStage.SETTINGS -> common.copy(settings = settings)
        MinduelStage.PRIVACY -> common.copy(privacy = privacy)
        MinduelStage.HISTORY -> common.copy(history = history)
        MinduelStage.FRIENDS -> common.copy(friends = friends)
        MinduelStage.FRIEND_PROFILE -> common.copy(friendProfile = friendProfile)
        MinduelStage.REPORT -> common.copy(report = report)
        MinduelStage.APPEAL -> common.copy(appeal = appeal)
        MinduelStage.LOADING,
        MinduelStage.MAINTENANCE,
        MinduelStage.REQUIRED_UPDATE,
        MinduelStage.LANGUAGE,
        MinduelStage.ONBOARDING,
        -> common
    }
}

@HiltViewModel
@Suppress("LargeClass", "TooManyFunctions") // Application-level coordinator for the prototype navigation state machine.
internal class MinduelAppViewModel
    @Inject
    constructor(
        private val startupUseCases: StartupUseCases,
        private val identityUseCases: IdentityUseCases,
        private val assessmentUseCases: AssessmentUseCases,
        private val matchingUseCases: MatchingUseCases,
        private val accountUseCases: AccountUseCases,
        private val preferences: MinduelPreferences,
        private val sessionVault: SessionVault,
        private val loginCredentialVault: LoginCredentialVault,
        private val externalCredentialAdapter: ExternalCredentialAdapter,
        private val realtimeClient: MinduelRealtimeClient,
        private val mediaClientFactory: BattleMediaClientFactory,
        @ApplicationContext private val context: Context,
    ) : ViewModel() {
        private val mutableState =
            MutableStateFlow(
                MinduelAppState(
                    authentication = rememberedLoginState() ?: AuthenticationUiState(),
                ),
            )
        private var authenticatedAccountId: UUID? = null
        private var mediaClient: LiveKitBattleMediaClient? = null
        private var mediaStateJob: Job? = null
        private var handledMediaReconnectCount: Int = 0
        private var controlRecoveryPending: Boolean = false
        private var catalogueSearchJob: Job? = null
        private var aliasAvailabilityJob: Job? = null
        val state: StateFlow<MinduelAppState> = mutableState.asStateFlow()
        val shellState: StateFlow<MinduelShellState> =
            state
                .map(MinduelAppState::toShellState)
                .distinctUntilChanged()
                .stateIn(viewModelScope, SharingStarted.Eagerly, mutableState.value.toShellState())

        fun routeState(stage: MinduelStage): Flow<MinduelAppState> =
            state.map { it.forRoute(stage) }.distinctUntilChanged()

        fun routeSnapshot(stage: MinduelStage): MinduelAppState = mutableState.value.forRoute(stage)

        init {
            restoreAndCheckBackend()
            collectRealtime()
            collectAccessibilityPreferences()
        }

        fun restoreNavigation(stage: MinduelStage) {
            val destination =
                if (
                    stage.requiresAuthenticatedSession() &&
                    !SessionRecoveryPolicy.canRecover(sessionVault.accessToken(), sessionVault.hasRefreshCredential())
                ) {
                    MinduelStage.AUTHENTICATION
                } else {
                    stage
                }
            mutableState.update { it.copy(stage = destination, message = null) }
        }

        fun handleDeepLink(uri: Uri?) {
            MagicLinkDeepLinkParser.token(uri?.toString())?.let { token ->
                mutableState.update {
                    it.copy(
                        stage = MinduelStage.AUTHENTICATION,
                        authentication = it.authentication.copy(mode = AuthenticationMode.LOGIN, token = token),
                        message = null,
                    )
                }
                submitAuthentication()
                return
            }
            val destination = MinduelDeepLinkValidator.destination(uri?.toString()) ?: return
            restoreNavigation(destination)
            when (destination) {
                MinduelStage.DISCOVERY -> showDiscovery()
                MinduelStage.PROFILE -> showProfile()
                MinduelStage.SETTINGS -> showSettings()
                MinduelStage.PRIVACY -> showPrivacy()
                MinduelStage.HISTORY -> showHistory()
                else -> Unit
            }
        }

        fun toggleProvisionalLanguage() {
            mutableState.update { current ->
                current.copy(
                    selectedLanguage =
                        if (current.selectedLanguage == ContentLanguage.ENGLISH) {
                            ContentLanguage.ARABIC
                        } else {
                            ContentLanguage.ENGLISH
                        },
                )
            }
        }

        fun selectLanguage(language: ContentLanguage) {
            mutableState.update { it.copy(selectedLanguage = language) }
        }

        fun confirmLanguage() {
            val language = mutableState.value.selectedLanguage
            viewModelScope.launch {
                preferences.setLanguage(language)
                mutableState.update {
                    it.copy(
                        stage = if (it.changingLanguageFromSettings) MinduelStage.SETTINGS else MinduelStage.ONBOARDING,
                        changingLanguageFromSettings = false,
                        settings = it.settings.copy(languageLabel = language.wireName),
                    )
                }
            }
        }

        fun showOnboarding() {
            mutableState.update { it.copy(stage = MinduelStage.ONBOARDING) }
        }

        fun acknowledgeOnboarding() {
            viewModelScope.launch {
                preferences.setOnboardingComplete(true)
                mutableState.update { it.copy(onboardingAcknowledged = true, stage = MinduelStage.CONSENT) }
                loadPolicies()
            }
        }

        fun toggleConsent(choice: ConsentChoice) {
            mutableState.update { current ->
                val value = current.consentSelection
                current.copy(
                    consentSelection =
                        when (choice) {
                            ConsentChoice.ADULT -> value.copy(adult = !value.adult)
                            ConsentChoice.TERMS -> value.copy(terms = !value.terms)
                            ConsentChoice.PRIVACY_COMMUNITY -> value.copy(privacyCommunity = !value.privacyCommunity)
                            ConsentChoice.PROFILING -> value.copy(profiling = !value.profiling)
                            ConsentChoice.MATCHING -> value.copy(matching = !value.matching)
                            ConsentChoice.ANALYTICS -> value.copy(analytics = !value.analytics)
                        },
                    message = null,
                )
            }
        }

        fun selectAllConsents() {
            mutableState.update { current ->
                val selected = !current.consentSelection.allSelected
                current.copy(
                    consentSelection = ConsentSelection(selected, selected, selected, selected, selected, selected),
                    message = null,
                )
            }
        }

        fun setMicrophoneGranted(granted: Boolean) {
            mutableState.update { MinduelAppStateReducer.microphonePermission(it, granted) }
        }

        fun continueFromConsent() {
            val current = mutableState.value
            when {
                !current.consentSelection.mandatoryAccepted -> mutableState.update { it.copy(message = AppMessage.REQUIRED_CONSENT) }
                !microphoneReady() -> mutableState.update { it.copy(message = AppMessage.MICROPHONE_PERMISSION_DENIED) }
                !current.hasCurrentRequiredPolicies() ->
                    mutableState.update { it.copy(message = AppMessage.POLICIES_UNAVAILABLE) }
                else -> {
                    val session = sessionVault.load()
                    if (session == null) {
                        mutableState.update { it.copy(stage = MinduelStage.AUTHENTICATION, message = null) }
                    } else {
                        viewModelScope.launch {
                            runCatching { recordSelectedConsents(session.accessToken) }.fold(
                                onSuccess = { mutableState.update { it.copy(stage = MinduelStage.PROFILE_SETUP, message = null) } },
                                onFailure = { mutableState.update { it.copy(message = AppMessage.POLICIES_UNAVAILABLE) } },
                            )
                        }
                    }
                }
            }
        }

        fun changeAuthenticationMode(mode: AuthenticationMode) {
            if (mutableState.value.authentication.busy || mode == mutableState.value.authentication.mode) return
            updateAuthentication {
                val remembered = loginCredentialVault.load().takeIf { mode == AuthenticationMode.LOGIN }
                copy(
                    mode = mode,
                    email = remembered?.email ?: email,
                    password = remembered?.password.orEmpty(),
                    token = "",
                    verificationCode = "",
                    challengeId = null,
                    codeEmail = null,
                    cooldownUntilEpochMillis = null,
                    message = null,
                    isError = false,
                )
            }
        }

        fun changeAlias(value: String) = updateAuthentication { copy(alias = value.take(60), message = null) }

        fun changeEmail(value: String) =
            updateAuthentication {
                if (email.trim().equals(value.trim(), ignoreCase = true)) {
                    copy(email = value.take(254), message = null)
                } else {
                    copy(email = value.take(254), verificationCode = "", challengeId = null, codeEmail = null, message = null)
                }
            }

        fun changeToken(value: String) = updateAuthentication { copy(token = value.take(4096), message = null) }

        fun changeVerificationCode(value: String) =
            updateAuthentication {
                copy(verificationCode = value.filter { it in '0'..'9' }.take(6), message = null)
            }

        fun changePassword(value: String) = updateAuthentication { copy(password = value.take(128), message = null) }

        fun changeAccountSex(value: AccountSex) = updateAuthentication { copy(sex = value, message = null) }

        fun changeAccountAge(value: AccountAgeBand) = updateAuthentication { copy(ageBand = value, message = null) }

        private fun accountFeedback(
            resource: Int,
            error: Boolean = true,
        ) {
            val configuration = android.content.res.Configuration(context.resources.configuration)
            configuration.setLocale(
                java.util.Locale.forLanguageTag(
                    if (mutableState.value.selectedLanguage ==
                        ContentLanguage.ARABIC
                    ) {
                        "ar"
                    } else {
                        "en"
                    },
                ),
            )
            val text = context.createConfigurationContext(configuration).getString(resource)
            updateAuthentication { copy(message = text, isError = error) }
        }

        fun requestEmailCode() {
            val auth = mutableState.value.authentication
            if (auth.busy || (auth.cooldownUntilEpochMillis ?: 0L) > System.currentTimeMillis()) return
            if (!AccountValidation.emailValid(auth.email)) {
                accountFeedback(AccountR.string.auth_email_invalid)
                return
            }
            setAuthenticationBusy(true)
            viewModelScope.launch {
                try {
                    val result =
                        identityUseCases.requestEmailCode(
                            auth.email.trim(),
                            if (auth.mode == AuthenticationMode.RECOVERY) "RESET" else "REGISTER",
                            if (mutableState.value.selectedLanguage == ContentLanguage.ARABIC) "ar" else "en",
                        )
                    updateAuthentication {
                        withEmailCodeChallenge(
                            requestedEmail = auth.email,
                            requestedMode = auth.mode,
                            newChallengeId = result.challengeId,
                            cooldownUntil = System.currentTimeMillis() + result.cooldownSeconds * 1000L,
                            localDevelopmentCode = result.localDevelopmentCode,
                            localAutofillEnabled = BuildConfig.DEBUG && BuildConfig.ENABLE_LOCAL_IDENTITY_PROVIDER,
                        )
                    }
                    accountFeedback(AccountR.string.auth_code_sent, false)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    accountFailure(failure)
                } finally {
                    setAuthenticationBusy(false)
                }
            }
        }

        fun submitAuthentication() {
            val auth = mutableState.value.authentication
            if (auth.busy) return
            if (auth.token.isNotBlank()) {
                submitMagicLinkAuthentication()
                return
            }
            val error = AccountValidation.validate(auth)
            if (error != null) {
                accountFeedback(
                    when (error) {
                        AccountValidationError.NAME -> AccountR.string.auth_name_invalid
                        AccountValidationError.EMAIL -> AccountR.string.auth_email_invalid
                        AccountValidationError.PASSWORD_REQUIRED -> AccountR.string.auth_password_required
                        AccountValidationError.PASSWORD -> AccountR.string.auth_password_invalid
                        AccountValidationError.CODE -> AccountR.string.auth_code_invalid
                        AccountValidationError.SEX -> AccountR.string.auth_sex_required
                        AccountValidationError.AGE -> AccountR.string.auth_age_required
                    },
                )
                return
            }
            setAuthenticationBusy(true)
            viewModelScope.launch {
                try {
                    val accountDeviceId =
                        UUID
                            .nameUUIDFromBytes(
                                (
                                    preferences.getOrCreateInstallationId() + ":email:" +
                                        auth.email.trim().lowercase(java.util.Locale.ROOT)
                                ).toByteArray(Charsets.UTF_8),
                            ).toString()
                    val response =
                        identityUseCases.authenticateEmail(
                            when (auth.mode) {
                                AuthenticationMode.STARTER -> "register"
                                AuthenticationMode.LOGIN -> "password/login"
                                AuthenticationMode.RECOVERY -> "password/reset"
                            },
                            EmailAccountRequest(
                                auth.email.trim(),
                                auth.password,
                                accountDeviceId,
                                deviceName(),
                                auth.challengeId,
                                auth.verificationCode.takeIf { it.isNotBlank() },
                                auth.alias.trim().takeIf {
                                    auth.mode ==
                                        AuthenticationMode.STARTER
                                },
                                auth.sex?.name,
                                auth.ageBand?.name,
                            ),
                        )
                    preferences.setAuthenticationDeviceId(accountDeviceId)
                    sessionVault.save(SessionTokens(response.accessToken, response.refreshToken, response.sessionId))
                    loginCredentialVault.save(
                        StoredLoginCredentials(
                            email = auth.email.trim(),
                            password = auth.password,
                        ),
                    )
                    authenticatedAccountId = UUID.fromString(response.accountId)
                    realtimeClient.connect(response.accessToken)
                    // The server issues the session before policy recording; retain it if that separate step fails.
                    val consentsRecorded =
                        mutableState.value.consentSelection.mandatoryAccepted &&
                            runCatching { recordSelectedConsents(response.accessToken) }.isSuccess
                    val existingProfile =
                        if (auth.mode != AuthenticationMode.STARTER) {
                            runCatching {
                                accountUseCases.profile(response.accessToken, UUID.randomUUID().toString())
                            }.getOrNull()
                        } else {
                            null
                        }
                    mutableState.update { current ->
                        current.copy(
                            authentication = AuthenticationUiState(mode = AuthenticationMode.LOGIN, email = auth.email),
                            stage =
                                when {
                                    !consentsRecorded -> MinduelStage.CONSENT
                                    existingProfile != null -> MinduelStage.DISCOVERY
                                    else -> MinduelStage.PROFILE_SETUP
                                },
                            message = null,
                        )
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    accountFailure(failure)
                } finally {
                    setAuthenticationBusy(false)
                }
            }
        }

        private fun accountFailure(failure: Exception) {
            val kind = failureKind(failure)
            accountFeedback(
                when (kind) {
                    NetworkFailureKind.COOLDOWN -> AccountR.string.auth_rate_limited
                    NetworkFailureKind.AUTHENTICATION, NetworkFailureKind.VALIDATION ->
                        AuthenticationFailureMessage.forMode(mutableState.value.authentication.mode)
                    NetworkFailureKind.OFFLINE -> AccountR.string.auth_network_failed
                    NetworkFailureKind.MAINTENANCE, NetworkFailureKind.DEPENDENCY_UNAVAILABLE ->
                        AccountR.string.auth_service_unavailable
                    NetworkFailureKind.UNSUPPORTED_VERSION -> AccountR.string.auth_update_required
                    NetworkFailureKind.UNKNOWN -> AccountR.string.auth_unexpected_failed
                },
            )
        }

        fun requestMagicLink() {
            val email =
                mutableState.value.authentication.email
                    .trim()
            if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                mutableState.update { it.copy(message = AppMessage.EMAIL_INVALID) }
                return
            }
            viewModelScope.launch {
                setAuthenticationBusy(true)
                val result =
                    runCatching {
                        val redirectNonce = UUID.randomUUID().toString()
                        val response =
                            identityUseCases.requestMagicLink(
                                MagicLinkRequestRequest(email, magicLinkLanguage(), redirectNonce),
                                UUID.randomUUID().toString(),
                                UUID.randomUUID().toString(),
                            )
                        val localToken =
                            if (BuildConfig.ENABLE_LOCAL_IDENTITY_PROVIDER) {
                                identityUseCases.takeLocalMagicLinkToken(
                                    email,
                                    redirectNonce,
                                    UUID.randomUUID().toString(),
                                )
                            } else {
                                null
                            }
                        response to localToken
                    }
                mutableState.update {
                    it.copy(
                        authentication =
                            it.authentication.copy(
                                token = result.getOrNull()?.second ?: it.authentication.token,
                                cooldownUntilEpochMillis =
                                    result.getOrNull()?.first?.cooldownSeconds?.let { seconds ->
                                        System.currentTimeMillis() +
                                            seconds * 1_000L
                                    },
                            ),
                        message = if (result.isSuccess) AppMessage.LINK_SENT else AppMessage.AUTHENTICATION_FAILED,
                        failureKind = result.exceptionOrNull()?.let(::failureKind),
                    )
                }
                setAuthenticationBusy(false)
            }
        }

        private fun submitMagicLinkAuthentication() {
            val auth = mutableState.value.authentication
            if (auth.mode == AuthenticationMode.STARTER && auth.alias.trim().length !in 3..30) {
                mutableState.update { it.copy(message = AppMessage.ALIAS_INVALID) }
                return
            }
            if (auth.token.isBlank()) {
                if (auth.email.isNotBlank()) requestMagicLink() else mutableState.update { it.copy(message = AppMessage.TOKEN_REQUIRED) }
                return
            }
            viewModelScope.launch {
                setAuthenticationBusy(true)
                val result =
                    runCatching {
                        val response =
                            identityUseCases.redeemMagicLink(
                                MagicLinkRedeemRequest(auth.token.trim(), preferences.getOrCreateInstallationId(), deviceName()),
                                UUID.randomUUID().toString(),
                                UUID.randomUUID().toString(),
                            )
                        preferences.setAuthenticationDeviceId(preferences.getOrCreateInstallationId())
                        sessionVault.save(SessionTokens(response.accessToken, response.refreshToken, response.sessionId))
                        authenticatedAccountId = UUID.fromString(response.accountId)
                        realtimeClient.connect(response.accessToken)
                        recordSelectedConsents(response.accessToken)
                        response
                    }
                mutableState.update { current ->
                    if (result.isSuccess) {
                        current.copy(
                            stage = onboardingStage(result.getOrThrow().onboardingState),
                            profileSetup = current.profileSetup.copy(alias = auth.alias.trim()),
                            message = null,
                        )
                    } else {
                        current.copy(message = AppMessage.AUTHENTICATION_FAILED, failureKind = result.exceptionOrNull()?.let(::failureKind))
                    }
                }
                if (result.isSuccess && mutableState.value.stage == MinduelStage.PROFILE_SETUP) {
                    scheduleProfileAliasAvailabilityCheck(auth.alias.trim(), debounceMillis = 0L)
                }
                setAuthenticationBusy(false)
            }
        }

        fun providerConfigurationRequired() {
            mutableState.update { it.copy(message = AppMessage.PROVIDER_UNAVAILABLE) }
        }

        fun authenticateWithProvider(kind: ExternalCredentialKind) {
            viewModelScope.launch {
                setAuthenticationBusy(true)
                val result =
                    runCatching {
                        val nonce = UUID.randomUUID().toString()
                        val assertion = externalCredentialAdapter.assertion(kind, nonce)
                        val response =
                            identityUseCases.providerLogin(
                                ProviderLoginRequest(
                                    provider =
                                        when (kind) {
                                            ExternalCredentialKind.GOOGLE -> ProviderLoginProvider.GOOGLE
                                            ExternalCredentialKind.PASSKEY -> ProviderLoginProvider.PASSKEY
                                        },
                                    assertion = assertion,
                                    nonce = nonce,
                                    deviceId = preferences.getOrCreateInstallationId(),
                                    deviceName = deviceName(),
                                    language =
                                        if (mutableState.value.selectedLanguage == ContentLanguage.ARABIC) {
                                            ProviderLoginLanguage.ar
                                        } else {
                                            ProviderLoginLanguage.en
                                        },
                                ),
                                UUID.randomUUID().toString(),
                                UUID.randomUUID().toString(),
                            )
                        preferences.setAuthenticationDeviceId(preferences.getOrCreateInstallationId())
                        sessionVault.save(SessionTokens(response.accessToken, response.refreshToken, response.sessionId))
                        authenticatedAccountId = UUID.fromString(response.accountId)
                        realtimeClient.connect(response.accessToken)
                        recordSelectedConsents(response.accessToken)
                        response
                    }
                mutableState.update { current ->
                    result.fold(
                        onSuccess = { current.copy(stage = onboardingStage(it.onboardingState), message = null) },
                        onFailure = { current.copy(message = AppMessage.PROVIDER_UNAVAILABLE) },
                    )
                }
                setAuthenticationBusy(false)
            }
        }

        private fun profileFeedback(resource: Int) {
            val configuration = android.content.res.Configuration(context.resources.configuration)
            configuration.setLocale(java.util.Locale.forLanguageTag(if (mutableState.value.selectedLanguage == ContentLanguage.ARABIC) "ar" else "en"))
            val text = context.createConfigurationContext(configuration).getString(resource)
            mutableState.update { it.copy(profileSetup = it.profileSetup.copy(message = text, isError = true), message = null) }
        }

        fun changeProfileAlias(value: String) {
            if (mutableState.value.profileSetup.busy) return
            val filtered = value.filterNot { it == '\n' || it == '\r' }.take(30)
            aliasAvailabilityJob?.cancel()
            mutableState.update {
                it.copy(
                    profileSetup =
                        it.profileSetup.copy(
                            alias = filtered,
                            aliasAvailability = ProfileAliasAvailability.NOT_CHECKED,
                            message = null,
                            isError = false,
                        ),
                    message = null,
                )
            }
            scheduleProfileAliasAvailabilityCheck(filtered)
        }

        private fun scheduleProfileAliasAvailabilityCheck(
            alias: String,
            debounceMillis: Long = 400L,
        ) {
            aliasAvailabilityJob?.cancel()
            val normalizedAlias = alias.trim()
            if (!LocalizedTextPolicy.isAliasValid(normalizedAlias)) return
            val current = mutableState.value
            if (current.editingExistingProfile && normalizedAlias == current.profileOverview.alias) {
                mutableState.update {
                    it.copy(profileSetup = it.profileSetup.copy(aliasAvailability = ProfileAliasAvailability.AVAILABLE))
                }
                return
            }
            val token = profileRequestAccessToken()
            if (token == null) {
                mutableState.update {
                    it.copy(profileSetup = it.profileSetup.copy(aliasAvailability = ProfileAliasAvailability.CHECK_FAILED))
                }
                return
            }
            mutableState.update {
                it.copy(profileSetup = it.profileSetup.copy(aliasAvailability = ProfileAliasAvailability.CHECKING))
            }
            aliasAvailabilityJob =
                viewModelScope.launch {
                    if (debounceMillis > 0L) delay(debounceMillis)
                    val availability =
                        try {
                            if (identityUseCases.isAliasAvailable(normalizedAlias, token, UUID.randomUUID().toString())) {
                                ProfileAliasAvailability.AVAILABLE
                            } else {
                                ProfileAliasAvailability.UNAVAILABLE
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            ProfileAliasAvailability.CHECK_FAILED
                        }
                    mutableState.update { latest ->
                        if (latest.profileSetup.alias.trim() == normalizedAlias) {
                            latest.copy(profileSetup = latest.profileSetup.copy(aliasAvailability = availability))
                        } else {
                            latest
                        }
                    }
                }
        }

        fun selectAvatar(avatarId: String) {
            if (mutableState.value.profileSetup.busy) return
            if (com.minduel.feature.profile.MinduelCuratedAvatars.none { it.id == avatarId && !it.isPhotoPicker }) return
            mutableState.update { it.copy(profileSetup = it.profileSetup.copy(selectedAvatarId = avatarId, customAvatarBytes = null, message = null), message = null) }
        }

        fun selectProfilePhoto(uri: Uri) {
            if (mutableState.value.profileSetup.busy || mutableState.value.stage != MinduelStage.PROFILE_SETUP) return
            mutableState.update { it.copy(profileSetup = it.profileSetup.copy(busy = true, message = null)) }
            viewModelScope.launch {
                try {
                    val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { ProfilePhotoDecoder.read(context.contentResolver, uri) }
                    mutableState.update { it.copy(profileSetup = it.profileSetup.copy(customAvatarBytes = bytes, selectedAvatarId = null, message = null), message = null) }
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { profileFeedback(com.minduel.feature.profile.R.string.profile_photo_failed) }
                finally { mutableState.update { it.copy(profileSetup = it.profileSetup.copy(busy = false)) } }
            }
        }

        suspend fun loadProfileAvatar(id: String): ByteArray? {
            val token = profileRequestAccessToken() ?: return null
            return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val cache = ProfileAvatarDiskCache(context.cacheDir)
                cache.read(id) ?: identityUseCases.profileAvatarImage(id, token)?.also { cache.write(id, it) }
            }
        }

        fun changeAvatarCataloguePage(page: Int) {
            if (mutableState.value.profileSetup.busy) return
            mutableState.update { it.copy(profileSetup = it.profileSetup.copy(cataloguePage = page.coerceIn(0, 1))) }
        }

        fun backToAuthentication() {
            if (mutableState.value.profileSetup.busy) return
            mutableState.update { it.copy(stage = if (it.editingExistingProfile) MinduelStage.PROFILE else MinduelStage.AUTHENTICATION, message = null) }
        }

        fun savePublicIdentity() {
            val profile = mutableState.value.profileSetup
            if (profile.busy) return
            aliasAvailabilityJob?.cancel()
            val alias = profile.alias.trim()
            if (!LocalizedTextPolicy.isAliasValid(alias) || profile.selectedAvatarId == null && profile.customAvatarBytes == null) {
                profileFeedback(com.minduel.feature.profile.R.string.profile_required)
                return
            }
            val token = profileRequestAccessToken()
            if (token == null) {
                mutableState.update { it.copy(message = AppMessage.AUTHENTICATION_FAILED, stage = MinduelStage.AUTHENTICATION) }
                return
            }
            mutableState.update { it.copy(profileSetup = it.profileSetup.copy(busy = true, message = null), message = null) }
            viewModelScope.launch {
                try {
                    val current = mutableState.value
                    val aliasChanged = !current.editingExistingProfile || alias != current.profileOverview.alias
                    if (aliasChanged && !identityUseCases.isAliasAvailable(alias, token, UUID.randomUUID().toString())) {
                        mutableState.update {
                            it.copy(profileSetup = it.profileSetup.copy(aliasAvailability = ProfileAliasAvailability.UNAVAILABLE))
                        }
                        profileFeedback(com.minduel.feature.profile.R.string.profile_alias_unavailable)
                        return@launch
                    }
                    val photo = profile.customAvatarBytes
                    val avatarId = if (photo != null) {
                        identityUseCases.uploadProfileAvatar(photo, token).also { id ->
                            mutableState.update { it.copy(profileSetup = it.profileSetup.copy(selectedAvatarId = id, customAvatarBytes = null)) }
                        }
                    } else requireNotNull(profile.selectedAvatarId)
                    val saved = identityUseCases.updatePublicIdentity(alias, avatarId, token, UUID.randomUUID().toString(), UUID.randomUUID().toString())
                    mutableState.update { current -> current.copy(
                        stage = if (current.editingExistingProfile) MinduelStage.PROFILE else MinduelStage.ASSESSMENT_INTRO,
                        profileSetup =
                            current.profileSetup.copy(
                                alias = saved.alias,
                                aliasAvailability = ProfileAliasAvailability.AVAILABLE,
                                selectedAvatarId = saved.avatarId,
                                message = null,
                            ),
                        profileOverview = current.profileOverview.copy(alias = saved.alias, avatarId = saved.avatarId),
                        editingExistingProfile = false, message = null,
                    ) }
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (failure: Exception) {
                    if (failure.message?.contains("HTTP 409") == true) {
                        mutableState.update {
                            it.copy(profileSetup = it.profileSetup.copy(aliasAvailability = ProfileAliasAvailability.UNAVAILABLE))
                        }
                    }
                    profileFeedback(when {
                        failure.message?.contains("HTTP 409") == true -> com.minduel.feature.profile.R.string.profile_alias_unavailable
                        failure.message?.contains("HTTP 403") == true || failure.message?.contains("HTTP 400") == true -> com.minduel.feature.profile.R.string.profile_avatar_invalid
                        else -> com.minduel.feature.profile.R.string.profile_connection_failed
                    })
                } finally { mutableState.update { it.copy(profileSetup = it.profileSetup.copy(busy = false)) } }
            }
        }

        private fun profileRequestAccessToken(): String? =
            SessionRecoveryPolicy.tokenForRequest(sessionVault.accessToken(), sessionVault.hasRefreshCredential())

        @Suppress("LongMethod") // Sequential orchestration is kept explicit so partial state cannot escape.
        private var assessmentPendingCompetition: JoinCompetitionQueueRequest? = null
        private var assessmentPendingRandom = false
        private var pendingAnswerKey: Pair<String, String>? = null

        fun continueAfterAssessment() {
            val competition = assessmentPendingCompetition
            val random = assessmentPendingRandom
            assessmentPendingCompetition = null
            assessmentPendingRandom = false
            when {
                competition != null -> joinQueue(competition)
                random -> joinRandomQueue()
                else -> showDiscovery()
            }
        }

        private suspend fun ensureAssessmentBatch(accessToken: String): Boolean {
            val result = runCatching { assessmentUseCases.assessment(assessmentLanguage(), accessToken, UUID.randomUUID().toString()) }
            val assessment = result.getOrNull()
            if (assessment != null && assessment.progress.gameReady &&
                (assessment.progress.answeredItems < 128 || assessment.progress.complete)) return true
            mutableState.update { it.copy(stage = MinduelStage.ASSESSMENT_INTRO,
                assessmentIntro = it.assessmentIntro.copy(answeredItems = assessment?.progress?.answeredItems ?: 0,
                    totalItems = 128, loading = false),
                message = if (assessment == null) AppMessage.ASSESSMENT_UNAVAILABLE else null) }
            return false
        }

        fun startAssessment() {
            if (mutableState.value.assessmentIntro.loading) return
            val accessToken = sessionVault.load()?.accessToken
            if (accessToken == null) {
                mutableState.update { it.copy(message = AppMessage.AUTHENTICATION_FAILED, stage = MinduelStage.AUTHENTICATION) }
                return
            }
            viewModelScope.launch {
                mutableState.update { it.copy(assessmentIntro = it.assessmentIntro.copy(loading = true), message = null) }
                val result =
                    runCatching {
                        assessmentUseCases.assessment(assessmentLanguage(), accessToken, UUID.randomUUID().toString())
                    }
                mutableState.update { current ->
                    result.fold(
                        onSuccess = { assessment ->
                            val restoredAnswers = assessment.items.mapNotNull { item ->
                                item.savedAnswer?.let { item.id to it }
                            }.toMap()
                            val nextIndex =
                                AssessmentNavigation.indexForNextOrder(
                                    assessment.items.map { it.order },
                                    assessment.progress.nextOrder,
                                    assessment.progress.answeredItems,
                                )
                            val question = assessment.items.getOrNull(nextIndex)
                            current.copy(
                                assessmentIntro =
                                    current.assessmentIntro.copy(
                                        totalItems = assessment.totalItems,
                                        answeredItems = assessment.progress.answeredItems,
                                        loading = false,
                                        ready = true,
                                    ),
                                assessmentVersionId = assessment.assessmentVersionId,
                                assessmentItems = assessment.items,
                                assessmentIndex = nextIndex,
                                assessmentRevision = assessment.progress.serverRevision,
                                assessmentAnswers = restoredAnswers,
                                assessmentQuestion =
                                    AssessmentQuestionUiState(
                                        versionId = assessment.assessmentVersionId,
                                        currentOrder = question?.order ?: 1,
                                        totalItems = assessment.totalItems,
                                        batchStartOrder = assessment.progress.batchStartOrder,
                                        batchEndOrder = assessment.progress.batchEndOrder,
                                        dimensionId = question?.dimensionId ?: 1,
                                        contentLanguage = question?.contentLanguage ?: "en",
                                        wording = question?.wording.orEmpty(),
                                        optionA = question?.optionA.orEmpty(),
                                        optionB = question?.optionB.orEmpty(),
                                        selectedAnswer = question?.id?.let(restoredAnswers::get),
                                    ),
                                stage =
                                    if (assessment.progress.complete) {
                                        MinduelStage.ASSESSMENT_RESULTS
                                    } else if (assessment.progress.gameReady) {
                                        MinduelStage.ASSESSMENT_BATCH_COMPLETE
                                    } else {
                                        MinduelStage.ASSESSMENT_QUESTION
                                    },
                                message = null,
                            )
                        },
                        onFailure = { error ->
                            current.copy(
                                assessmentIntro = current.assessmentIntro.copy(loading = false, ready = false),
                                message = AppMessage.ASSESSMENT_UNAVAILABLE,
                                failureKind = failureKind(error),
                            )
                        },
                    )
                }
                result.getOrNull()?.let { assessment ->
                    when {
                        assessment.progress.complete -> loadAffinitySummary(accessToken)
                        assessment.progress.answeredItems == 128 ->
                            completeAndLoadSummary(accessToken, assessment.assessmentVersionId, assessment.progress.serverRevision)
                    }
                }
            }
        }

        fun backFromAssessmentQuestion() {
            val current = mutableState.value
            if (current.assessmentQuestion.busy) return
            if (current.assessmentIndex < current.assessmentQuestion.batchStartOrder) {
                mutableState.update { it.copy(stage = MinduelStage.ASSESSMENT_INTRO, message = null) }
                return
            }
            val nextIndex = current.assessmentIndex - 1
            val item = current.assessmentItems[nextIndex]
            mutableState.update {
                it.copy(
                    assessmentIndex = nextIndex,
                    assessmentQuestion =
                        it.assessmentQuestion.copy(
                            currentOrder = item.order,
                            dimensionId = item.dimensionId,
                            contentLanguage = item.contentLanguage,
                            wording = item.wording,
                            optionA = item.optionA,
                            optionB = item.optionB,
                            selectedAnswer = it.assessmentAnswers[item.id],
                            message = null,
                            isError = false,
                        ),
                    message = null,
                )
            }
        }

        @Suppress("ReturnCount")
        fun answerAssessment(answer: Int) {
            if (!AssessmentAnswer.isValid(answer)) return
            val current = mutableState.value
            if (current.assessmentQuestion.busy) return
            val item = current.assessmentItems.getOrNull(current.assessmentIndex) ?: return
            val versionId = current.assessmentVersionId ?: return
            val commandFingerprint = "${versionId}:${item.id}:${answer}:${current.assessmentRevision}"
            val answerKey = pendingAnswerKey?.takeIf { it.first == commandFingerprint }?.second ?: UUID.randomUUID().toString()
            pendingAnswerKey = commandFingerprint to answerKey
            val accessToken = sessionVault.load()?.accessToken ?: return
            // Claim the question synchronously so rapid taps cannot dispatch two
            // commands with the same revision and different idempotency keys.
            mutableState.update { it.copy(assessmentQuestion = it.assessmentQuestion.copy(busy = true), message = null) }
            viewModelScope.launch {
                val result =
                    runCatching {
                        assessmentUseCases.saveResponse(
                            SaveAssessmentResponseRequest(item.id, versionId, answer, current.assessmentRevision + 1),
                            accessToken,
                            answerKey,
                            UUID.randomUUID().toString(),
                        )
                    }
                val saved = result.getOrNull()
                if (saved == null) {
                    mutableState.update {
                        it.copy(
                            assessmentQuestion = it.assessmentQuestion.copy(busy = false),
                            message = AppMessage.ASSESSMENT_ANSWER_FAILED,
                        )
                    }
                    return@launch
                }
                pendingAnswerKey = null
                mutableState.update { it.copy(assessmentRevision = saved.serverRevision,
                    assessmentAnswers = it.assessmentAnswers + (item.id to answer),
                    assessmentIntro = it.assessmentIntro.copy(answeredItems = saved.progress.answeredItems),
                    assessmentQuestion = it.assessmentQuestion.copy(busy = false)) }
                if (saved.progress.complete) {
                    completeAndLoadSummary(accessToken, versionId, saved.serverRevision)
                    return@launch
                }
                if (saved.progress.gameReady) {
                    mutableState.update { it.copy(stage = MinduelStage.ASSESSMENT_BATCH_COMPLETE, message = null) }
                    return@launch
                }
                val nextIndex =
                    AssessmentNavigation.indexForNextOrder(
                        current.assessmentItems.map { it.order },
                        saved.progress.nextOrder,
                        current.assessmentIndex + 1,
                    )
                val next = current.assessmentItems[nextIndex]
                mutableState.update {
                    it.copy(
                        assessmentIndex = nextIndex,
                        assessmentRevision = saved.serverRevision,
                        assessmentAnswers = it.assessmentAnswers + (item.id to answer),
                        assessmentQuestion =
                            it.assessmentQuestion.copy(
                                currentOrder = next.order,
                                dimensionId = next.dimensionId,
                                contentLanguage = next.contentLanguage,
                                wording = next.wording,
                                optionA = next.optionA,
                                optionB = next.optionB,
                                selectedAnswer = it.assessmentAnswers[next.id],
                                busy = false,
                            ),
                        message = null,
                    )
                }
            }
        }

        fun backToAssessmentIntro() {
            mutableState.update { it.copy(stage = MinduelStage.ASSESSMENT_INTRO, message = null) }
        }

        fun showDiscovery() {
            val accessToken = sessionVault.load()?.accessToken ?: return
            viewModelScope.launch {
                mutableState.update {
                    it.copy(
                        stage = MinduelStage.DISCOVERY,
                        discovery = it.discovery.copy(loading = it.discovery.items.isEmpty()),
                        message = null,
                    )
                }
                val result =
                    runCatching { matchingUseCases.competitions(contentLanguage(), null, accessToken, UUID.randomUUID().toString()) }
                mutableState.update { current ->
                    result.fold(
                        onSuccess = { response ->
                            current.copy(
                                discovery =
                                    DiscoveryUiState(
                                        items =
                                            response.items.map { item ->
                                                DiscoveryCompetition(
                                                    item.competitionId,
                                                    item.competitionVersionId,
                                                    item.title,
                                                    item.summary,
                                                    item.category,
                                                    item.difficulty.name,
                                                    item.warnings,
                                                )
                                            },
                                        activityBucket = response.activityBucket.name,
                                    ),
                                message = null,
                            )
                        },
                        onFailure = { error ->
                            current.copy(
                                discovery = current.discovery.copy(loading = false),
                                message = AppMessage.DISCOVERY_FAILED,
                                failureKind = failureKind(error),
                            )
                        },
                    )
                }
            }
        }

        fun searchCompetitions(query: String) {
            catalogueSearchJob?.cancel()
            catalogueSearchJob =
                viewModelScope.launch {
                    delay(300)
                    val accessToken = sessionVault.load()?.accessToken ?: return@launch
                    mutableState.update { it.copy(discovery = it.discovery.copy(loading = true)) }
                    val result =
                        runCatching {
                            matchingUseCases.competitions(
                                contentLanguage(),
                                query.trim().ifBlank { null },
                                accessToken,
                                UUID.randomUUID().toString(),
                            )
                        }
                    mutableState.update { current ->
                        result.fold(
                            onSuccess = { response ->
                                current.copy(
                                    discovery =
                                        DiscoveryUiState(
                                            items =
                                                response.items.map { item ->
                                                    DiscoveryCompetition(
                                                        item.competitionId,
                                                        item.competitionVersionId,
                                                        item.title,
                                                        item.summary,
                                                        item.category,
                                                        item.difficulty.name,
                                                        item.warnings,
                                                    )
                                                },
                                            activityBucket = response.activityBucket.name,
                                        ),
                                    message = null,
                                )
                            },
                            onFailure = { error ->
                                current.copy(
                                    discovery = current.discovery.copy(loading = false),
                                    message = AppMessage.DISCOVERY_FAILED,
                                    failureKind = failureKind(error),
                                )
                            },
                        )
                    }
                }
        }

        fun openCompetition(competitionVersionId: String) {
            val accessToken = sessionVault.load()?.accessToken ?: return
            viewModelScope.launch {
                mutableState.update {
                    it.copy(
                        stage = MinduelStage.COMPETITION_DETAILS,
                        competitionDetails = CompetitionDetailsUiState(competitionVersionId = competitionVersionId, loading = true),
                        message = null,
                    )
                }
                val result =
                    runCatching {
                        matchingUseCases.competition(
                            competitionVersionId,
                            contentLanguage(),
                            accessToken,
                            UUID.randomUUID().toString(),
                        )
                    }
                mutableState.update { current ->
                    result.fold(
                        onSuccess = { detail ->
                            current.copy(
                                competitionDetails =
                                    CompetitionDetailsUiState(
                                        competitionVersionId = competitionVersionId,
                                        title = detail.title,
                                        description = detail.description,
                                        examples = detail.examples,
                                        difficulty = detail.difficulty.name,
                                        durationMinutes = detail.duration,
                                        warnings = detail.warnings,
                                        activityBucket = detail.activityBucket.name,
                                        joinable = detail.joinable,
                                    ),
                                message = null,
                            )
                        },
                        onFailure = { error ->
                            current.copy(
                                competitionDetails = current.competitionDetails.copy(loading = false),
                                message = AppMessage.DISCOVERY_FAILED,
                                failureKind = failureKind(error),
                            )
                        },
                    )
                }
            }
        }

        fun backToDiscovery() {
            mutableState.update { it.copy(stage = MinduelStage.DISCOVERY, message = null) }
        }

        fun joinCompetitionQueue() {
            val current = mutableState.value
            if (!current.competitionDetails.joinable) {
                mutableState.update { it.copy(message = AppMessage.COMPETITION_NOT_JOINABLE) }
                return
            }
            joinQueue(
                request =
                    JoinCompetitionQueueRequest(
                        current.competitionDetails.competitionVersionId,
                        contentLanguage(),
                        CLIENT_PROTOCOL_VERSION,
                        microphoneReady(),
                        NETWORK_CLASS,
                    ),
            )
        }

        fun joinRandomQueue() {
            if (mutableState.value.discovery.queueBusy) return
            assessmentPendingRandom = true
            assessmentPendingCompetition = null
            val accessToken = sessionVault.load()?.accessToken ?: return
            realtimeClient.connect(accessToken)
            if (!microphoneReady()) {
                mutableState.update { it.copy(message = AppMessage.QUEUE_JOIN_FAILED) }
                return
            }
            viewModelScope.launch {
                mutableState.update { it.copy(discovery = it.discovery.copy(queueBusy = true), message = null) }
                if (!ensureAssessmentBatch(accessToken)) {
                    mutableState.update { it.copy(discovery = it.discovery.copy(queueBusy = false)) }
                    return@launch
                }
                assessmentPendingRandom = false
                val result =
                    runCatching {
                        matchingUseCases.joinRandom(
                            JoinRandomQueueRequest(contentLanguage(), CLIENT_PROTOCOL_VERSION, emptyList(), true, NETWORK_CLASS),
                            accessToken,
                            UUID.randomUUID().toString(),
                            UUID.randomUUID().toString(),
                        )
                    }
                mutableState.update { current ->
                    result.fold(
                        onSuccess = { queue ->
                            current.copy(
                                stage = MinduelStage.RANDOM_MATCH,
                                discovery = current.discovery.copy(queueBusy = false),
                                randomMatch =
                                    RandomMatchUiState(
                                        ownAlias = current.profileSetup.alias,
                                        ownAvatarId = current.profileSetup.selectedAvatarId.orEmpty(),
                                        queueMembershipId = queue.queueMembershipId,
                                        microphoneReady = microphoneReady(),
                                        networkQuality = NetworkQuality.GOOD,
                                        contentBoundaries = emptyList(),
                                    ),
                                matchSearch =
                                    MatchSearchUiState(
                                        competitionTitle = current.competitionDetails.title,
                                        competitionSummary = current.competitionDetails.description,
                                        difficulty = current.competitionDetails.difficulty,
                                        participants = 0,
                                    ),
                                activeQueueMembershipId = queue.queueMembershipId,
                                message = null,
                            )
                        },
                        onFailure = { error ->
                            current.copy(
                                discovery = current.discovery.copy(queueBusy = false),
                                message = AppMessage.QUEUE_JOIN_FAILED,
                                failureKind = failureKind(error),
                            )
                        },
                    )
                }
            }
        }

        fun cancelMatchSearch() {
            val accessToken = sessionVault.load()?.accessToken ?: return
            viewModelScope.launch {
                mutableState.update {
                    it.copy(
                        matchSearch = it.matchSearch.copy(busy = true),
                        randomMatch = it.randomMatch.copy(stopping = true),
                        message = null,
                    )
                }
                val result =
                    runCatching {
                        matchingUseCases.cancel(accessToken, UUID.randomUUID().toString(), UUID.randomUUID().toString())
                    }
                mutableState.update { current ->
                    if (result.isSuccess) {
                        current.copy(
                            stage =
                                if (current.stage == MinduelStage.RANDOM_MATCH) {
                                    MinduelStage.DISCOVERY
                                } else {
                                    MinduelStage.COMPETITION_DETAILS
                                },
                            matchSearch = MatchSearchUiState(),
                            randomMatch = RandomMatchUiState(),
                            activeQueueMembershipId = null,
                            message = null,
                        )
                    } else {
                        current.copy(
                            matchSearch = current.matchSearch.copy(busy = false),
                            randomMatch = current.randomMatch.copy(stopping = false),
                            message = AppMessage.QUEUE_CANCEL_FAILED,
                        )
                    }
                }
            }
        }

        private fun onMatchFound(event: MatchFoundEvent) {
            val current = mutableState.value
            if (current.stage !in setOf(MinduelStage.MATCH_SEARCH, MinduelStage.RANDOM_MATCH) ||
                event.sequence < current.activeSequence
            ) {
                return
            }
            mutableState.update {
                it.copy(
                    stage = MinduelStage.MATCH_PREVIEW,
                    activeMatchId = event.matchId.toString(),
                    activeBattleId = event.battleId.toString(),
                    activeOpponentParticipantId = event.safeOpponent.participantId.toString(),
                    activeOpponentAvatarId = event.safeOpponent.avatarId,
                    activeSequence = event.sequence,
                    matchPreview =
                        MatchPreviewUiState(
                            ownAlias = it.profileSetup.alias,
                            ownAvatarId = it.profileSetup.selectedAvatarId.orEmpty(),
                            ownRank = "",
                            opponentAlias = event.safeOpponent.alias,
                            opponentAvatarId = event.safeOpponent.avatarId,
                            opponentRank = "",
                            leaseExpiresAt = event.leaseExpiresAt,
                            serverTimeAtReceipt = event.serverTime,
                        ),
                    message = null,
                )
            }
        }

        fun acceptMatch() = respondToMatch(AcceptMatchDecision.ACCEPT)

        fun rejectMatch() = respondToMatch(AcceptMatchDecision.DECLINE)

        private fun respondToMatch(decision: AcceptMatchDecision) {
            val current = mutableState.value
            val matchId = current.activeMatchId ?: return
            val accessToken = sessionVault.load()?.accessToken ?: return
            viewModelScope.launch {
                mutableState.update { it.copy(matchPreview = it.matchPreview.copy(responding = true), message = null) }
                val result =
                    runCatching {
                        matchingUseCases.respond(
                            matchId = matchId,
                            decision = decision,
                            expectedLeaseVersion = 0,
                            accessToken = accessToken,
                            idempotencyKey = UUID.randomUUID().toString(),
                            correlationId = UUID.randomUUID().toString(),
                        )
                    }
                mutableState.update { state ->
                    result.fold(
                        onSuccess = { response ->
                            if (decision == AcceptMatchDecision.DECLINE) {
                                state.copy(
                                    stage = MinduelStage.DISCOVERY,
                                    activeMatchId = null,
                                    activeBattleId = null,
                                    message = null,
                                )
                            } else {
                                state.copy(
                                    stage = if (response.battleId != null) MinduelStage.RECONNECTING else MinduelStage.MATCH_PREVIEW,
                                    activeBattleId = response.battleId ?: state.activeBattleId,
                                    matchPreview = state.matchPreview.copy(responding = false),
                                    reconnecting = ReconnectingUiState(retrying = response.battleId != null),
                                    message = null,
                                )
                            }
                        },
                        onFailure = {
                            state.copy(
                                matchPreview = state.matchPreview.copy(responding = false),
                                message = AppMessage.MATCH_RESPONSE_FAILED,
                            )
                        },
                    )
                }
                if (result.getOrNull()?.battleId != null) restoreBattleSnapshot()
            }
        }

        fun retryBattleConnection() = restoreBattleSnapshot()

        fun leaveBattleForMainScreen() = leaveBattle(LeaveBattleReason.USER_EXIT, reportIntent = false)

        fun emergencyExitBattle() = leaveBattle(LeaveBattleReason.SAFETY, reportIntent = true)

        private fun leaveBattle(
            reason: LeaveBattleReason,
            reportIntent: Boolean,
        ) {
            val current = mutableState.value
            val battleId = current.activeBattleId?.let(UUID::fromString)
            if (battleId != null) {
                realtimeClient.send(
                    LeaveBattleCommand(
                        REALTIME_SCHEMA_VERSION,
                        UUID.randomUUID(),
                        battleId,
                        current.activeSequence,
                        OffsetDateTime.now(),
                        reason,
                        reportIntent,
                    ).toJsonString(),
                )
            }
            closeMedia()
            clearPersistedBattleRecovery()
            mutableState.update {
                it.copy(
                    stage = MinduelStage.DISCOVERY,
                    activeBattleId = null,
                    activeMatchId = null,
                    reconnecting = ReconnectingUiState(),
                    message = null,
                )
            }
        }

        private fun restoreBattleSnapshot() {
            val current = mutableState.value
            val battleId = current.activeBattleId ?: return
            val accessToken = sessionVault.load()?.accessToken ?: return
            viewModelScope.launch {
                mutableState.update {
                    it.copy(
                        stage = MinduelStage.RECONNECTING,
                        reconnecting = it.reconnecting.copy(retrying = true),
                        message = null,
                    )
                }
                val result =
                    runCatching {
                        matchingUseCases.snapshot(
                            battleId,
                            current.activeSequence,
                            accessToken,
                            UUID.randomUUID().toString(),
                        )
                    }
                mutableState.update { state ->
                    result.fold(
                        onSuccess = { snapshot ->
                            state.copy(
                                stage = MinduelStage.BATTLE,
                                activeSequence = snapshot.sequence,
                                reconnecting = ReconnectingUiState(),
                                battle =
                                    state.battle.copy(
                                        ownAlias = state.profileSetup.alias,
                                        ownAvatarId = state.profileSetup.selectedAvatarId.orEmpty(),
                                        opponentAlias = snapshot.opponent.alias,
                                        opponentAvatarId = snapshot.opponent.avatarId,
                                        remaining = snapshot.deadline.orEmpty(),
                                        phase = snapshot.state.toUiPhase(),
                                    ),
                                message = null,
                            )
                        },
                        onFailure = {
                            state.copy(
                                reconnecting = ReconnectingUiState(false),
                                message = AppMessage.BATTLE_RESTORE_FAILED,
                                failureKind = result.exceptionOrNull()?.let(::failureKind),
                            )
                        },
                    )
                }
            }
        }

        private fun onRoundStarted(event: RoundStartedEvent) {
            val current = mutableState.value
            if (event.battleId.toString() != current.activeBattleId || event.sequence <= current.activeSequence) return
            mutableState.update {
                it.copy(
                    stage = MinduelStage.BATTLE,
                    activeSequence = event.sequence,
                    battle =
                        it.battle.copy(
                            question = event.wording,
                            scoringGuidance = event.scoringGuidance,
                            roundNumber = event.roundNumber,
                            remaining = event.deadline.toString(),
                            phase = BattleUiPhase.QUESTION,
                            speakerSeat = event.firstSpeakerSeat.name,
                            answerStarted = false,
                            answerCompleted = false,
                            selectedScore = null,
                            scoreAccepted = false,
                            receivedScore = null,
                            receivedScoreId = null,
                            selectedFairness = null,
                            fairnessAccepted = false,
                            discussionReady = false,
                            nextRoundReady = false,
                            submitting = false,
                        ),
                )
            }
        }

        private fun onCompetitionOptions(event: CompetitionOptionsEvent) {
            mutableState.update {
                it.copy(
                    activeSequence = event.sequence,
                    battle =
                        it.battle.copy(
                            phase = BattleUiPhase.NEGOTIATION,
                            competitionOptionSetVersion = event.optionSetVersion,
                            competitionOptions = event.options.map { option -> CompetitionChoiceUi(option.id.toString(), option.title) },
                            selectedCompetitionId = null,
                        ),
                )
            }
        }

        private fun onCompetitionSelected(event: CompetitionSelectedEvent) {
            mutableState.update {
                it.copy(
                    activeSequence = event.sequence,
                    battle =
                        it.battle.copy(
                            phase = BattleUiPhase.WAITING,
                            competitionOptions = emptyList(),
                            selectedCompetitionId = event.competitionVersionId.toString(),
                        ),
                )
            }
        }

        private fun onAnswerCompleted(event: AnswerCompletedEvent) {
            mutableState.update {
                it.copy(
                    activeSequence = event.sequence,
                    battle = it.battle.copy(phase = BattleUiPhase.SCORING, answerCompleted = true, submitting = false),
                )
            }
        }

        private fun onPeerScoreAccepted(event: PeerScoreAcceptedEvent) {
            mutableState.update {
                it.copy(
                    activeSequence = event.sequence,
                    pendingRealtimeCommand = null,
                    battle =
                        it.battle.copy(
                            selectedScore = event.ownSubmittedScore ?: it.battle.selectedScore,
                            scoreAccepted = true,
                            submitting = false,
                            phase = BattleUiPhase.WAITING,
                        ),
                )
            }
        }

        private fun onBothScoresLocked(event: BothScoresLockedEvent) {
            mutableState.update {
                it.copy(activeSequence = event.sequence, battle = it.battle.copy(phase = BattleUiPhase.WAITING))
            }
        }

        private fun onScoresRevealed(event: ScoresRevealedEvent) {
            mutableState.update {
                it.copy(
                    activeSequence = event.sequence,
                    battle =
                        it.battle.copy(
                            phase = BattleUiPhase.FAIRNESS,
                            receivedScore = event.receivedScore,
                            receivedScoreId = event.receivedScoreId.toString(),
                            selectedFairness = null,
                            fairnessAccepted = false,
                            submitting = false,
                        ),
                )
            }
        }

        private fun onFairnessAccepted(event: FairnessResponseAcceptedEvent) {
            mutableState.update {
                it.copy(
                    activeSequence = event.sequence,
                    battle =
                        it.battle.copy(
                            selectedFairness = event.response.name == "FAIR",
                            fairnessAccepted = true,
                            submitting = false,
                            phase = BattleUiPhase.WAITING,
                        ),
                )
            }
        }

        private fun onDiscussionStarted(event: RoundDiscussionStartedEvent) {
            mutableState.update {
                it.copy(
                    activeSequence = event.sequence,
                    battle =
                        it.battle.copy(
                            phase = BattleUiPhase.DISCUSSION,
                            remaining = event.softDeadline.toString(),
                            discussionReady = false,
                        ),
                )
            }
        }

        private fun onRoundCompleted(event: RoundCompletedEvent) {
            mutableState.update {
                it.copy(
                    activeSequence = event.sequence,
                    battle =
                        it.battle.copy(
                            phase = if (event.nextRoundNumber == null) BattleUiPhase.WAITING else BattleUiPhase.ROUND_READY,
                            nextRoundReady = false,
                        ),
                )
            }
        }

        private fun onAnswerTurnStarted(event: AnswerTurnStartedEvent) {
            val current = mutableState.value
            if (event.battleId.toString() != current.activeBattleId || event.sequence <= current.activeSequence) return
            mutableState.update {
                it.copy(
                    activeSequence = event.sequence,
                    activeAnswerTurnId = event.answerTurnId.toString(),
                    battle =
                        it.battle.copy(
                            phase = BattleUiPhase.ANSWER,
                            speakerSeat = event.speakerSeat.name,
                            remaining = event.deadline.toString(),
                            answerStarted = false,
                            answerCompleted = false,
                        ),
                )
            }
        }

        @Suppress("ReturnCount") // Guard clauses reject incomplete authoritative battle state.
        fun voteForCompetition(competitionId: String) {
            val current = mutableState.value
            val battleId = current.activeBattleId?.let(UUID::fromString) ?: return
            val version = current.battle.competitionOptionSetVersion ?: return
            val optionId = runCatching { UUID.fromString(competitionId) }.getOrNull() ?: return
            val command =
                CompetitionVoteCommand(
                    REALTIME_SCHEMA_VERSION,
                    UUID.randomUUID(),
                    battleId,
                    current.activeSequence,
                    OffsetDateTime.now(),
                    optionId,
                    version,
                )
            if (realtimeClient.send(command.toJsonString())) {
                mutableState.update { it.copy(battle = it.battle.copy(selectedCompetitionId = competitionId)) }
            }
        }

        fun startBattleAnswer() = sendAnswerCommand(start = true)

        fun completeBattleAnswer() = sendAnswerCommand(start = false)

        private fun sendAnswerCommand(start: Boolean) {
            val current = mutableState.value
            val battleId = current.activeBattleId?.let(UUID::fromString) ?: return
            val answerTurnId = current.activeAnswerTurnId?.let(UUID::fromString) ?: return
            val json =
                if (start) {
                    AnswerStartedCommand(
                        REALTIME_SCHEMA_VERSION,
                        UUID.randomUUID(),
                        battleId,
                        current.activeSequence,
                        OffsetDateTime.now(),
                        current.battle.roundNumber,
                        answerTurnId,
                    ).toJsonString()
                } else {
                    AnswerCompletedCommand(
                        REALTIME_SCHEMA_VERSION,
                        UUID.randomUUID(),
                        battleId,
                        current.activeSequence,
                        OffsetDateTime.now(),
                        current.battle.roundNumber,
                        answerTurnId,
                    ).toJsonString()
                }
            if (realtimeClient.send(json)) {
                mutableState.update {
                    it.copy(
                        battle =
                            it.battle.copy(
                                answerStarted = it.battle.answerStarted || start,
                                answerCompleted = !start,
                            ),
                    )
                }
            }
        }

        @Suppress("ReturnCount") // Guard clauses prevent duplicate or unauthenticated submission.
        fun submitBattleFairness(fair: Boolean) {
            val current = mutableState.value
            if (current.battle.fairnessAccepted) return
            val battleId = current.activeBattleId?.let(UUID::fromString) ?: return
            val scoreId = current.battle.receivedScoreId?.let(UUID::fromString) ?: return
            val command =
                SubmitFairnessResponseCommand(
                    REALTIME_SCHEMA_VERSION,
                    UUID.randomUUID(),
                    battleId,
                    current.activeSequence,
                    OffsetDateTime.now(),
                    current.battle.roundNumber,
                    scoreId,
                    if (fair) FairnessResponse.FAIR else FairnessResponse.UNFAIR,
                )
            if (realtimeClient.send(command.toJsonString())) {
                mutableState.update { it.copy(battle = it.battle.copy(selectedFairness = fair, submitting = true)) }
            }
        }

        fun markDiscussionReady() = sendReadiness(discussion = true)

        fun markNextRoundReady() = sendReadiness(discussion = false)

        private fun sendReadiness(discussion: Boolean) {
            val current = mutableState.value
            val battleId = current.activeBattleId?.let(UUID::fromString) ?: return
            val json =
                if (discussion) {
                    DiscussionReadyCommand(
                        REALTIME_SCHEMA_VERSION,
                        UUID.randomUUID(),
                        battleId,
                        current.activeSequence,
                        OffsetDateTime.now(),
                        current.battle.roundNumber,
                        ready = true,
                        requestExtension = false,
                    ).toJsonString()
                } else {
                    NextRoundReadyCommand(
                        REALTIME_SCHEMA_VERSION,
                        UUID.randomUUID(),
                        battleId,
                        current.activeSequence,
                        OffsetDateTime.now(),
                        current.battle.roundNumber,
                        ready = true,
                    ).toJsonString()
                }
            if (realtimeClient.send(json)) {
                mutableState.update {
                    it.copy(
                        battle =
                            if (discussion) {
                                it.battle.copy(discussionReady = true)
                            } else {
                                it.battle.copy(nextRoundReady = true)
                            },
                    )
                }
            }
        }

        fun selectBattleScore(score: Int) {
            if (score in 0..10 && !mutableState.value.battle.scoreAccepted) {
                mutableState.update { it.copy(battle = it.battle.copy(selectedScore = score), message = null) }
            }
        }

        @Suppress("ReturnCount")
        fun submitBattleScore() {
            val current = mutableState.value
            if (current.battle.scoreAccepted) return
            val battleId = current.activeBattleId?.let(UUID::fromString) ?: return
            val answerTurnId = current.activeAnswerTurnId?.let(UUID::fromString) ?: return
            val score = current.battle.selectedScore ?: return
            val command =
                SubmitPeerScoreCommand(
                    schemaVersion = REALTIME_SCHEMA_VERSION,
                    clientCommandId = UUID.randomUUID(),
                    battleId = battleId,
                    expectedSequence = current.activeSequence,
                    sentAt = OffsetDateTime.now(),
                    roundNumber = current.battle.roundNumber,
                    answerTurnId = answerTurnId,
                    score = score,
                )
            if (!realtimeClient.send(command.toJsonString())) {
                mutableState.update { it.copy(message = AppMessage.SCORE_SUBMIT_FAILED) }
                return
            }
            mutableState.update {
                it.copy(
                    battle = it.battle.copy(submitting = true),
                    pendingRealtimeCommand = command.toJsonString(),
                    message = null,
                )
            }
        }

        fun toggleBattleMute() {
            val targetMuted = !mutableState.value.battle.muted
            if (!targetMuted && !microphoneReady()) return
            viewModelScope.launch {
                val applied =
                    runCatching {
                        mediaClient?.setMicrophoneEnabled(
                            enabled = !targetMuted,
                            explicitUserAction = true,
                        ) == true
                    }.getOrDefault(false)
                if (applied) mutableState.update { it.copy(battle = it.battle.copy(muted = targetMuted)) }
            }
        }

        fun cycleBattleAudioRoute() {
            mediaClient?.selectNextAudioRoute()
        }

        fun showSafetyAction() {
            mutableState.update {
                it.copy(
                    stage = MinduelStage.REPORT,
                    report =
                        ReportUiState(
                            battleId = it.activeBattleId.orEmpty(),
                            targetParticipantId = it.activeOpponentParticipantId.orEmpty(),
                            participantAlias = it.battle.opponentAlias,
                            battleLabel = it.competitionDetails.title,
                        ),
                )
            }
        }

        @Suppress("ReturnCount") // Guard clauses require both current credentials and battle context.
        fun blockBattleOpponent() {
            val current = mutableState.value
            val accessToken = sessionVault.load()?.accessToken ?: return
            val battleId = current.activeBattleId ?: return
            val opponentId = current.activeOpponentParticipantId ?: return
            viewModelScope.launch {
                runCatching {
                    accountUseCases.block(
                        CreateBlockRequest(opponentId, BlockContextType.BATTLE, battleId),
                        accessToken,
                        UUID.randomUUID().toString(),
                        UUID.randomUUID().toString(),
                    )
                }.onSuccess { emergencyExitBattle() }
                    .onFailure { mutableState.update { it.copy(message = AppMessage.FEATURE_UNAVAILABLE) } }
            }
        }

        private fun onBattleResultReady(event: BattleResultReadyEvent) {
            val current = mutableState.value
            if (event.battleId.toString() != current.activeBattleId || event.sequence <= current.activeSequence) return
            mutableState.update {
                it.copy(
                    stage = MinduelStage.MATCH_RESULT,
                    activeSequence = event.sequence,
                    matchResult =
                        MatchResultUiState(
                            battleId = event.battleId.toString(),
                            outcome = MatchOutcome.valueOf(event.outcome),
                            ownAlias = event.participantAlias,
                            ownAvatarId = it.profileSetup.selectedAvatarId.orEmpty(),
                            opponentAlias = event.opponentAlias,
                            opponentAvatarId = it.activeOpponentAvatarId.orEmpty(),
                            status = "FINAL",
                            ownRawScore = event.participantRawScore,
                            opponentRawScore = event.opponentRawScore,
                            ownStrikeTotal = event.participantStrikeTotal,
                            opponentStrikeTotal = event.opponentStrikeTotal,
                            ownPenalty = event.participantPenalty,
                            opponentPenalty = event.opponentPenalty,
                            ownAdjustedScore = event.participantAdjustedScore,
                            opponentAdjustedScore = event.opponentAdjustedScore,
                            experienceAward = event.experienceAward,
                            title = event.title,
                        ),
                )
            }
            closeMedia()
            clearPersistedBattleRecovery()
        }

        fun navigateMain(item: MinduelNavigationItem) {
            when (item) {
                MinduelNavigationItem.DISCOVER -> showDiscovery()
                MinduelNavigationItem.MATCH -> joinRandomQueue()
                MinduelNavigationItem.COMMUNITY -> showFriends()
                MinduelNavigationItem.HISTORY -> showHistory()
                MinduelNavigationItem.PROFILE -> showProfile()
            }
        }

        fun showProfile() {
            val accessToken = sessionVault.load()?.accessToken ?: return
            viewModelScope.launch {
                mutableState.update {
                    it.copy(
                        stage = MinduelStage.PROFILE,
                        profileOverview = it.profileOverview.copy(loading = true),
                        message = null,
                    )
                }
                val result = runCatching { accountUseCases.profile(accessToken, UUID.randomUUID().toString()) }
                mutableState.update { current ->
                    result.fold(
                        onSuccess = { profile ->
                            current.copy(
                                profileOverview =
                                    ProfileOverviewUiState(
                                        alias = profile.alias,
                                        avatarId = profile.avatarId,
                                        language = profile.language.name,
                                        selfDescription = profile.optionalFields.selfDescription,
                                        countryBand = profile.optionalFields.countryBand,
                                        education = profile.optionalFields.education,
                                        interests = profile.optionalFields.interests,
                                        selfDescriptionPublic = profile.visibilitySettings.selfDescription,
                                        countryBandPublic = profile.visibilitySettings.countryBand,
                                        educationPublic = profile.visibilitySettings.education,
                                        interestsPublic = profile.visibilitySettings.interests,
                                        interestsUsedForMatching = profile.matchingSettings.interests,
                                    ),
                                message = null,
                            )
                        },
                        onFailure = {
                            current.copy(
                                profileOverview = current.profileOverview.copy(loading = false),
                                message = AppMessage.PROFILE_LOAD_FAILED,
                            )
                        },
                    )
                }
            }
        }

        fun editProfileAlias() {
            val current = mutableState.value
            mutableState.update {
                it.copy(
                    stage = MinduelStage.PROFILE_SETUP,
                    profileSetup =
                        it.profileSetup.copy(
                            alias = current.profileOverview.alias,
                            aliasAvailability = ProfileAliasAvailability.AVAILABLE,
                            selectedAvatarId = current.profileOverview.avatarId,
                        ),
                    editingExistingProfile = true,
                    message = null,
                )
            }
        }

        fun setProfileVisibility(
            field: ProfileField,
            visible: Boolean,
        ) {
            if (field == ProfileField.ALIAS) return
            val request =
                PatchProfileRequest(
                    visibility =
                        when (field) {
                            ProfileField.BIO -> ProfileVisibilityPatch(bio = visible)
                            ProfileField.REGION -> ProfileVisibilityPatch(countryBand = visible)
                            ProfileField.EDUCATION -> ProfileVisibilityPatch(educationBand = visible)
                            ProfileField.INTERESTS -> ProfileVisibilityPatch(interests = visible)
                            ProfileField.ALIAS -> return
                        },
                )
            patchProfile(request)
        }

        fun setProfileInterestsForMatching(enabled: Boolean) =
            patchProfile(
                PatchProfileRequest(matchingUse = ProfileMatchingUsePatch(interests = enabled)),
            )

        private fun patchProfile(request: PatchProfileRequest) {
            val accessToken = sessionVault.load()?.accessToken ?: return
            viewModelScope.launch {
                mutableState.update { it.copy(profileOverview = it.profileOverview.copy(loading = true), message = null) }
                val result =
                    runCatching {
                        accountUseCases.patchProfile(
                            request,
                            accessToken,
                            UUID.randomUUID().toString(),
                            UUID.randomUUID().toString(),
                        )
                    }
                if (result.isSuccess) {
                    showProfile()
                } else {
                    mutableState.update {
                        it.copy(profileOverview = it.profileOverview.copy(loading = false), message = AppMessage.PROFILE_UPDATE_FAILED)
                    }
                }
            }
        }

        fun showSettings() {
            mutableState.update {
                it.copy(
                    stage = MinduelStage.SETTINGS,
                    settings =
                        SettingsUiState(
                            languageLabel = it.selectedLanguage.wireName,
                            versionName = BuildConfig.VERSION_NAME,
                            reduceMotion = it.reduceMotion,
                            fontScale = it.fontScale,
                        ),
                )
            }
        }

        fun showProfileDestination(destination: ProfileDestination) {
            when (destination) {
                ProfileDestination.ASSESSMENTS -> startAssessment()
                ProfileDestination.PRIVACY -> showPrivacy()
                ProfileDestination.HISTORY -> showHistory()
                ProfileDestination.SETTINGS -> showSettings()
            }
        }

        fun showSettingsDestination(destination: SettingsDestination) {
            when (destination) {
                SettingsDestination.LANGUAGE ->
                    mutableState.update {
                        it.copy(
                            stage = MinduelStage.LANGUAGE,
                            changingLanguageFromSettings = true,
                        )
                    }
                SettingsDestination.PRIVACY -> showPrivacy()
                SettingsDestination.NOTIFICATIONS -> loadNotificationPreferences()
                SettingsDestination.ACCESSIBILITY ->
                    mutableState.update { it.copy(settings = it.settings.copy(activeDestination = destination)) }
                SettingsDestination.SESSION_SECURITY -> loadSessions()
                SettingsDestination.ACCOUNT ->
                    mutableState.update { it.copy(settings = it.settings.copy(activeDestination = destination)) }
                SettingsDestination.AUDIO, SettingsDestination.HELP ->
                    mutableState.update {
                        it.copy(
                            message = AppMessage.FEATURE_UNAVAILABLE,
                        )
                    }
            }
        }

        fun updateAccessibilityPreferences(
            reduceMotion: Boolean,
            fontScale: Float,
        ) {
            viewModelScope.launch {
                preferences.setAccessibility(
                    AccessibilityPreferences(reduceMotion = reduceMotion, fontScale = fontScale),
                )
            }
        }

        private fun collectAccessibilityPreferences() {
            viewModelScope.launch {
                preferences.accessibility.collect { value ->
                    mutableState.update {
                        it.copy(
                            reduceMotion = value.reduceMotion,
                            fontScale = value.fontScale,
                            settings = it.settings.copy(reduceMotion = value.reduceMotion, fontScale = value.fontScale),
                        )
                    }
                }
            }
        }

        private fun loadNotificationPreferences() {
            val accessToken = sessionVault.load()?.accessToken ?: return
            viewModelScope.launch {
                mutableState.update {
                    it.copy(settings = it.settings.copy(activeDestination = SettingsDestination.NOTIFICATIONS, loading = true))
                }
                runCatching { accountUseCases.notificationPreferences(accessToken, UUID.randomUUID().toString()) }
                    .onSuccess { response ->
                        mutableState.update {
                            it.copy(
                                settings =
                                    it.settings.copy(
                                        loading = false,
                                        matchNotifications = response.match,
                                        accountSecurityNotifications = response.accountSecurity,
                                        moderationNotifications = response.moderation,
                                        operationsNotifications = response.operations,
                                        marketingNotifications = response.marketing,
                                        notificationVersion = response.version,
                                    ),
                            )
                        }
                    }.onFailure {
                        mutableState.update {
                            it.copy(
                                settings = it.settings.copy(loading = false),
                                message = AppMessage.FEATURE_UNAVAILABLE,
                            )
                        }
                    }
            }
        }

        fun updateNotificationPreference(
            name: String,
            enabled: Boolean,
        ) {
            val current = mutableState.value
            val accessToken = sessionVault.load()?.accessToken ?: return
            val settings = current.settings
            val request =
                PatchNotificationPreferencesRequest(
                    match = if (name == "match") enabled else settings.matchNotifications,
                    accountSecurity = if (name == "accountSecurity") enabled else settings.accountSecurityNotifications,
                    moderation = if (name == "moderation") enabled else settings.moderationNotifications,
                    operations = if (name == "operations") enabled else settings.operationsNotifications,
                    marketing = if (name == "marketing") enabled else settings.marketingNotifications,
                    expectedVersion = settings.notificationVersion,
                )
            viewModelScope.launch {
                runCatching {
                    accountUseCases.patchNotificationPreferences(
                        request,
                        accessToken,
                        UUID.randomUUID().toString(),
                        UUID.randomUUID().toString(),
                    )
                }.onSuccess { response ->
                    mutableState.update {
                        it.copy(
                            settings =
                                it.settings.copy(
                                    matchNotifications = response.match,
                                    accountSecurityNotifications = response.accountSecurity,
                                    moderationNotifications = response.moderation,
                                    operationsNotifications = response.operations,
                                    marketingNotifications = response.marketing,
                                    notificationVersion = response.version,
                                ),
                        )
                    }
                }.onFailure { mutableState.update { it.copy(message = AppMessage.FEATURE_UNAVAILABLE) } }
            }
        }

        private fun loadSessions() {
            val accessToken = sessionVault.load()?.accessToken ?: return
            viewModelScope.launch {
                mutableState.update {
                    it.copy(settings = it.settings.copy(activeDestination = SettingsDestination.SESSION_SECURITY, loading = true))
                }
                runCatching { accountUseCases.sessions(accessToken, UUID.randomUUID().toString()) }
                    .onSuccess { response ->
                        mutableState.update {
                            it.copy(
                                settings =
                                    it.settings.copy(
                                        loading = false,
                                        sessions =
                                            response.sessions.map { session ->
                                                SessionUi(
                                                    session.sessionId,
                                                    session.deviceName,
                                                    session.lastSeenAt,
                                                    session.current,
                                                    when (session.riskState.name) {
                                                        "HIGH" -> SessionRiskUi.HIGH
                                                        "ELEVATED" -> SessionRiskUi.ELEVATED
                                                        else -> SessionRiskUi.NORMAL
                                                    },
                                                )
                                            },
                                    ),
                            )
                        }
                    }.onFailure {
                        mutableState.update {
                            it.copy(
                                settings = it.settings.copy(loading = false),
                                message = AppMessage.FEATURE_UNAVAILABLE,
                            )
                        }
                    }
            }
        }

        fun revokeSession(sessionId: String) {
            val accessToken = sessionVault.load()?.accessToken ?: return
            viewModelScope.launch {
                runCatching {
                    accountUseCases.deleteSession(
                        sessionId,
                        accessToken,
                        UUID.randomUUID().toString(),
                        UUID.randomUUID().toString(),
                    )
                }.onSuccess { loadSessions() }
                    .onFailure { mutableState.update { it.copy(message = AppMessage.FEATURE_UNAVAILABLE) } }
            }
        }

        fun logoutCurrentSession() {
            val sessionId = sessionVault.loadRefreshCredential()?.sessionId ?: return
            val accessToken = sessionVault.load()?.accessToken ?: return
            viewModelScope.launch {
                runCatching {
                    accountUseCases.deleteSession(
                        sessionId,
                        accessToken,
                        UUID.randomUUID().toString(),
                        UUID.randomUUID().toString(),
                    )
                }.onSuccess {
                    realtimeClient.disconnect()
                    closeMedia()
                    sessionVault.clear()
                    mutableState.value =
                        MinduelAppState(
                            stage = MinduelStage.AUTHENTICATION,
                            authentication = rememberedLoginState() ?: AuthenticationUiState(mode = AuthenticationMode.LOGIN),
                        )
                }.onFailure { mutableState.update { it.copy(message = AppMessage.FEATURE_UNAVAILABLE) } }
            }
        }

        private fun rememberedLoginState(): AuthenticationUiState? =
            loginCredentialVault.load()?.let { credentials ->
                AuthenticationUiState(
                    mode = AuthenticationMode.LOGIN,
                    email = credentials.email,
                    password = credentials.password,
                )
            }

        fun setHistoryFilter(filter: HistoryFilter) {
            mutableState.update { it.copy(history = it.history.copy(selectedFilter = filter)) }
        }

        fun showHistory(loadMore: Boolean = false) {
            val accessToken = sessionVault.load()?.accessToken ?: return
            viewModelScope.launch {
                val cursor = if (loadMore) mutableState.value.history.nextCursor else null
                if (loadMore && cursor == null) return@launch
                mutableState.update { current ->
                    current.copy(
                        stage = MinduelStage.HISTORY,
                        history = current.history.copy(loading = !loadMore, loadingMore = loadMore),
                        message = null,
                    )
                }
                val result = runCatching { accountUseCases.history(contentLanguage(), cursor, accessToken, UUID.randomUUID().toString()) }
                mutableState.update { current ->
                    result.fold(
                        onSuccess = { response ->
                            val mapped =
                                response.items.map { item ->
                                    HistoryItemUi(
                                        item.battleId,
                                        item.date,
                                        item.competition.title,
                                        item.opponentAlias,
                                        when (item.outcome.name) {
                                            "WIN" -> HistoryFilter.WIN
                                            "LOSS" -> HistoryFilter.LOSS
                                            else -> HistoryFilter.DRAW
                                        },
                                        item.rawOwnScore,
                                        item.adjustedOwnScore,
                                    )
                                }
                            current.copy(
                                history =
                                    current.history.copy(
                                        items = if (loadMore) current.history.items + mapped else mapped,
                                        loading = false,
                                        loadingMore = false,
                                        nextCursor = response.nextCursor,
                                    ),
                                message = null,
                            )
                        },
                        onFailure = {
                            current.copy(
                                history = current.history.copy(loading = false, loadingMore = false),
                                message = AppMessage.HISTORY_LOAD_FAILED,
                            )
                        },
                    )
                }
            }
        }

        fun openHistoryBattle(battleId: String) {
            val item =
                mutableState.value.history.items
                    .firstOrNull { it.battleId == battleId } ?: return
            mutableState.update {
                it.copy(
                    matchResult =
                        MatchResultUiState(
                            battleId = item.battleId,
                            outcome =
                                when (item.outcome) {
                                    HistoryFilter.WIN -> MatchOutcome.WIN
                                    HistoryFilter.LOSS -> MatchOutcome.LOSS
                                    else -> MatchOutcome.DRAW
                                },
                            ownAlias = it.profileOverview.alias,
                            opponentAlias = item.opponentAlias.orEmpty(),
                            ownAdjustedScore = item.adjustedScore,
                        ),
                    stage = MinduelStage.MATCH_RESULT,
                )
            }
        }

        fun showFriends() {
            mutableState.update {
                it.copy(
                    stage = MinduelStage.FRIENDS,
                    friendProfile = FriendProfileUiState(),
                    message = null,
                )
            }
        }

        fun setFriendsTab(tab: FriendsTab) {
            mutableState.update { it.copy(friends = it.friends.copy(selectedTab = tab)) }
        }

        fun setRandomMatchingConsent(enabled: Boolean) {
            if (mutableState.value.randomMatch.queueMembershipId == null) {
                mutableState.update { it.copy(randomMatch = it.randomMatch.copy(matchingConsent = enabled)) }
            }
        }

        fun showFeatureUnavailable() {
            mutableState.update { it.copy(message = AppMessage.FEATURE_UNAVAILABLE) }
        }

        fun dismissFailure() {
            mutableState.update { it.copy(failureKind = null) }
        }

        fun retryCurrentFlow() {
            val current = mutableState.value
            mutableState.update { it.copy(failureKind = null) }
            when (current.stage) {
                MinduelStage.AUTHENTICATION -> if (current.authentication.token.isBlank()) requestMagicLink() else submitAuthentication()
                MinduelStage.ASSESSMENT_INTRO, MinduelStage.ASSESSMENT_QUESTION -> startAssessment()
                MinduelStage.DISCOVERY -> showDiscovery()
                MinduelStage.COMPETITION_DETAILS -> openCompetition(current.competitionDetails.competitionVersionId)
                MinduelStage.RANDOM_MATCH, MinduelStage.MATCH_SEARCH -> joinRandomQueue()
                MinduelStage.RECONNECTING, MinduelStage.BATTLE -> retryBattleConnection()
                MinduelStage.PROFILE -> showProfile()
                MinduelStage.HISTORY -> showHistory()
                MinduelStage.PRIVACY -> showPrivacy()
                else -> Unit
            }
        }

        fun openFriend(participantId: String) {
            val friend = mutableState.value.friends.items.firstOrNull { it.participantId == participantId } ?: return
            mutableState.update {
                it.copy(
                    stage = MinduelStage.FRIEND_PROFILE,
                    friendProfile = FriendProfileUiState(friend = friend),
                    message = null,
                )
            }
        }

        fun challengeFriend(participantId: String) {
            if (mutableState.value.friends.items.none { it.participantId == participantId }) return
            showFeatureUnavailable()
        }

        fun challengeSelectedFriend() {
            val participantId = mutableState.value.friendProfile.friend?.participantId ?: return
            challengeFriend(participantId)
        }

        fun toggleFriendMenu() {
            mutableState.update { it.copy(friendProfile = it.friendProfile.copy(menuExpanded = !it.friendProfile.menuExpanded)) }
        }

        fun showFriendReport() {
            val friend = mutableState.value.friendProfile.friend ?: return
            mutableState.update {
                it.copy(
                    stage = MinduelStage.REPORT,
                    report =
                        ReportUiState(
                            targetParticipantId = friend.participantId,
                            participantAlias = friend.alias,
                        ),
                )
            }
        }

        fun closeOverlay() {
            mutableState.update {
                it.copy(
                    stage =
                        when {
                            it.activeBattleId != null -> MinduelStage.BATTLE
                            it.report.battleId.isBlank() && it.friendProfile.friend != null -> MinduelStage.FRIEND_PROFILE
                            else -> MinduelStage.PROFILE
                        },
                    report = ReportUiState(),
                )
            }
        }

        fun selectReportReason(reason: ReportReason) {
            mutableState.update { it.copy(report = it.report.copy(selectedReason = reason)) }
        }

        fun changeReportNote(note: String) {
            mutableState.update { it.copy(report = it.report.copy(note = note)) }
        }

        fun setReportBlock(block: Boolean) {
            mutableState.update { it.copy(report = it.report.copy(blockAlso = block)) }
        }

        @Suppress("ReturnCount")
        fun submitReport() {
            val current = mutableState.value
            val accessToken = sessionVault.load()?.accessToken ?: return
            val reason = current.report.selectedReason ?: return
            if (current.report.submitting || current.report.submitted || current.report.targetParticipantId.isBlank()) return
            viewModelScope.launch {
                mutableState.update { it.copy(report = it.report.copy(submitting = true), message = null) }
                val result =
                    runCatching {
                        accountUseCases.report(
                            CreateReportRequest(
                                reasonCode =
                                    when (reason) {
                                        ReportReason.HARASSMENT -> "HARASSMENT"
                                        ReportReason.SPAM -> "SPAM"
                                        ReportReason.IMPERSONATION -> "IMPERSONATION"
                                        ReportReason.CHEATING, ReportReason.OTHER -> "OTHER"
                                    },
                                contextType =
                                    if (current.report.battleId.isBlank()) {
                                        ReportContextType.PROFILE
                                    } else {
                                        ReportContextType.BATTLE
                                    },
                                battleId = current.report.battleId.ifBlank { null },
                                targetParticipantId = current.report.targetParticipantId,
                                note = current.report.note,
                                blockAlso = current.report.blockAlso,
                            ),
                            accessToken,
                            UUID.randomUUID().toString(),
                            UUID.randomUUID().toString(),
                        )
                    }
                mutableState.update {
                    it.copy(
                        report = it.report.copy(submitting = false, submitted = result.isSuccess),
                        message = if (result.isSuccess) AppMessage.REPORT_SUBMITTED else AppMessage.REPORT_SUBMIT_FAILED,
                    )
                }
            }
        }

        fun changeAppealStatement(statement: String) {
            mutableState.update { it.copy(appeal = it.appeal.copy(statement = statement)) }
        }

        fun showAppeal(
            moderationActionId: String = "",
            decisionDate: String = "",
            reasonCategory: String = "",
            sanction: String = "",
            deadline: String = "",
        ) {
            mutableState.update {
                it.copy(
                    stage = MinduelStage.APPEAL,
                    appeal =
                        AppealUiState(
                            moderationActionId,
                            decisionDate,
                            reasonCategory,
                            sanction,
                            if (moderationActionId.isBlank()) "" else "Eligible",
                            deadline,
                            eligible = moderationActionId.isNotBlank(),
                        ),
                )
            }
        }

        fun saveAppealDraft() {
            mutableState.update { it.copy(appeal = it.appeal.copy(draftSaved = true)) }
        }

        @Suppress("ComplexCondition")
        fun submitAppeal() {
            val current = mutableState.value
            val accessToken = sessionVault.load()?.accessToken ?: return
            if (!current.appeal.eligible ||
                current.appeal.statement.isBlank() ||
                current.appeal.submitting ||
                current.appeal.submitted
            ) {
                return
            }
            viewModelScope.launch {
                mutableState.update { it.copy(appeal = it.appeal.copy(submitting = true), message = null) }
                val result =
                    runCatching {
                        accountUseCases.appeal(
                            CreateAppealRequest(current.appeal.moderationActionId, current.appeal.statement),
                            accessToken,
                            UUID.randomUUID().toString(),
                            UUID.randomUUID().toString(),
                        )
                    }
                mutableState.update {
                    it.copy(
                        appeal = it.appeal.copy(submitting = false, submitted = result.isSuccess),
                        message = if (result.isSuccess) AppMessage.APPEAL_SUBMITTED else AppMessage.APPEAL_SUBMIT_FAILED,
                    )
                }
            }
        }

        fun showPrivacy() {
            val accessToken = sessionVault.load()?.accessToken ?: return
            viewModelScope.launch {
                mutableState.update { it.copy(stage = MinduelStage.PRIVACY, privacy = it.privacy.copy(loading = true), message = null) }
                val profile = runCatching { accountUseCases.profile(accessToken, UUID.randomUUID().toString()) }
                val deletion = runCatching { accountUseCases.deletionStatus(accessToken, UUID.randomUUID().toString()) }.getOrNull()
                mutableState.update { current ->
                    profile.fold(
                        onSuccess = { value ->
                            current.copy(
                                privacy =
                                    current.privacy.copy(
                                        matchingEnabled = value.matchingSettings.affinityVector,
                                        deletionStatus = deletion?.status?.name,
                                        loading = false,
                                    ),
                                message = null,
                            )
                        },
                        onFailure = {
                            current.copy(
                                privacy = current.privacy.copy(loading = false),
                                message = AppMessage.PRIVACY_ACTION_FAILED,
                            )
                        },
                    )
                }
            }
        }

        fun setPrivacyMatching(enabled: Boolean) {
            val accessToken = sessionVault.load()?.accessToken ?: return
            viewModelScope.launch {
                mutableState.update { it.copy(privacy = it.privacy.copy(submitting = true), message = null) }
                val result =
                    runCatching {
                        accountUseCases.patchProfile(
                            PatchProfileRequest(matchingUse = ProfileMatchingUsePatch(affinityVector = enabled)),
                            accessToken,
                            UUID.randomUUID().toString(),
                            UUID.randomUUID().toString(),
                        )
                    }
                mutableState.update {
                    it.copy(
                        privacy =
                            it.privacy.copy(
                                matchingEnabled = if (result.isSuccess) enabled else it.privacy.matchingEnabled,
                                submitting = false,
                            ),
                        message = if (result.isFailure) AppMessage.PRIVACY_ACTION_FAILED else null,
                    )
                }
            }
        }

        fun setPrivacyAnalytics(enabled: Boolean) {
            val accessToken = sessionVault.load()?.accessToken ?: return
            val policy = mutableState.value.policies.firstOrNull { it.type == "OPTIONAL_ANALYTICS" }
            if (policy == null) {
                mutableState.update { it.copy(message = AppMessage.FEATURE_UNAVAILABLE) }
                return
            }
            viewModelScope.launch {
                mutableState.update { it.copy(privacy = it.privacy.copy(submitting = true), message = null) }
                val result =
                    runCatching {
                        identityUseCases.recordConsent(
                            RecordConsentRequest(
                                policy.type,
                                policy.version,
                                if (enabled) ConsentRecordDecision.ACCEPT else WITHDRAW,
                                consentLanguage(),
                                "ANDROID:PRIVACY_SETTINGS",
                            ),
                            accessToken,
                            UUID.randomUUID().toString(),
                            UUID.randomUUID().toString(),
                        )
                    }
                mutableState.update {
                    it.copy(
                        privacy =
                            it.privacy.copy(
                                analyticsEnabled = if (result.isSuccess) enabled else it.privacy.analyticsEnabled,
                                submitting = false,
                            ),
                        message = if (result.isFailure) AppMessage.PRIVACY_ACTION_FAILED else null,
                    )
                }
            }
        }

        fun showPrivacyExport() {
            val recentToken = sessionVault.load()?.accessToken ?: return
            mutableState.update {
                it.copy(privacy = it.privacy.copy(showExportDialog = true, recentAuthenticationToken = recentToken))
            }
        }

        fun showPrivacyDeletion() {
            val recentToken = sessionVault.load()?.accessToken ?: return
            mutableState.update {
                it.copy(privacy = it.privacy.copy(showDeletionDialog = true, recentAuthenticationToken = recentToken))
            }
        }

        fun dismissPrivacyDialog() {
            mutableState.update {
                it.copy(privacy = it.privacy.copy(showExportDialog = false, showDeletionDialog = false))
            }
        }

        fun changePrivacyToken(token: String) {
            mutableState.update { it.copy(privacy = it.privacy.copy(recentAuthenticationToken = token.take(4_096))) }
        }

        fun requestPrivacyExport() {
            val current = mutableState.value
            val accessToken = sessionVault.load()?.accessToken ?: return
            if (current.privacy.submitting || current.privacy.recentAuthenticationToken.isBlank()) return
            viewModelScope.launch {
                mutableState.update { it.copy(privacy = it.privacy.copy(submitting = true), message = null) }
                val result =
                    runCatching {
                        accountUseCases.requestExport(
                            RequestExportRequest(recentAuthenticationToken = current.privacy.recentAuthenticationToken),
                            accessToken,
                            UUID.randomUUID().toString(),
                            UUID.randomUUID().toString(),
                        )
                    }
                mutableState.update {
                    it.copy(
                        privacy =
                            it.privacy.copy(
                                exportStatus = result.getOrNull()?.status,
                                submitting = false,
                                showExportDialog = false,
                                recentAuthenticationToken = "",
                            ),
                        message = if (result.isSuccess) AppMessage.PRIVACY_ACTION_COMPLETE else AppMessage.PRIVACY_ACTION_FAILED,
                    )
                }
            }
        }

        fun requestAccountDeletion() {
            val current = mutableState.value
            val accessToken = sessionVault.load()?.accessToken ?: return
            if (current.privacy.submitting || current.privacy.recentAuthenticationToken.isBlank()) return
            viewModelScope.launch {
                mutableState.update { it.copy(privacy = it.privacy.copy(submitting = true), message = null) }
                val result =
                    runCatching {
                        accountUseCases.requestDeletion(
                            RequestDeletionRequest(recentAuthenticationToken = current.privacy.recentAuthenticationToken),
                            accessToken,
                            UUID.randomUUID().toString(),
                            UUID.randomUUID().toString(),
                        )
                    }
                mutableState.update {
                    it.copy(
                        privacy =
                            it.privacy.copy(
                                deletionStatus = result.getOrNull()?.status,
                                submitting = false,
                                showDeletionDialog = false,
                                recentAuthenticationToken = "",
                            ),
                        message = if (result.isSuccess) AppMessage.PRIVACY_ACTION_COMPLETE else AppMessage.PRIVACY_ACTION_FAILED,
                    )
                }
            }
        }

        fun backToProfile() {
            showProfile()
        }

        fun backToDiscoveryFromMain() {
            mutableState.update { it.copy(stage = MinduelStage.DISCOVERY) }
        }

        private suspend fun completeAndLoadSummary(
            accessToken: String,
            versionId: String,
            revision: Long,
        ) {
            mutableState.update { it.copy(assessmentQuestion = it.assessmentQuestion.copy(busy = true), message = null) }
            val completed =
                runCatching {
                    assessmentUseCases.complete(
                        CompleteAssessmentRequest(versionId, revision),
                        accessToken,
                        UUID.randomUUID().toString(),
                        UUID.randomUUID().toString(),
                    )
                }
            if (completed.isFailure) {
                mutableState.update {
                    it.copy(assessmentQuestion = it.assessmentQuestion.copy(busy = false), message = AppMessage.ASSESSMENT_ANSWER_FAILED)
                }
                return
            }
            loadAffinitySummary(accessToken)
        }

        private suspend fun loadAffinitySummary(accessToken: String) {
            mutableState.update {
                it.copy(stage = MinduelStage.ASSESSMENT_RESULTS, affinityResults = it.affinityResults.copy(loading = true), message = null)
            }
            val result =
                runCatching {
                    assessmentUseCases.summary(affinitySummaryLanguage(), accessToken, UUID.randomUUID().toString())
                }
            mutableState.update { current ->
                result.fold(
                    onSuccess = { summary ->
                        current.copy(
                            affinityResults =
                                AffinityResultsUiState(
                                    totalItems = current.assessmentIntro.totalItems,
                                    sections = summary.summarySections.map { AffinitySummaryItem(it.id, it.title, it.body) },
                                    confidenceBand = summary.confidenceBand.name,
                                    qualityNotice = summary.qualityNotice,
                                    matchingUse = summary.matchingUse,
                                    retakeAllowedAt = summary.retakeAllowedAt,
                                ),
                            message = null,
                        )
                    },
                    onFailure = {
                        current.copy(
                            affinityResults = current.affinityResults.copy(loading = false),
                            message = AppMessage.ASSESSMENT_SUMMARY_FAILED,
                        )
                    },
                )
            }
        }

        private fun joinQueue(request: JoinCompetitionQueueRequest) {
            if (mutableState.value.competitionDetails.joining) return
            assessmentPendingCompetition = request
            assessmentPendingRandom = false
            val accessToken = sessionVault.load()?.accessToken ?: return
            realtimeClient.connect(accessToken)
            if (!request.microphoneReady) {
                mutableState.update { it.copy(message = AppMessage.QUEUE_JOIN_FAILED) }
                return
            }
            viewModelScope.launch {
                mutableState.update { it.copy(competitionDetails = it.competitionDetails.copy(joining = true), message = null) }
                if (!ensureAssessmentBatch(accessToken)) {
                    mutableState.update { it.copy(competitionDetails = it.competitionDetails.copy(joining = false)) }
                    return@launch
                }
                assessmentPendingCompetition = null
                val result =
                    runCatching {
                        matchingUseCases.joinCompetition(
                            request,
                            accessToken,
                            UUID.randomUUID().toString(),
                            UUID.randomUUID().toString(),
                        )
                    }
                mutableState.update { current ->
                    result.fold(
                        onSuccess = { queue ->
                            current.copy(
                                stage = MinduelStage.MATCH_SEARCH,
                                competitionDetails = current.competitionDetails.copy(joining = false),
                                matchSearch =
                                    MatchSearchUiState(
                                        competitionTitle = current.competitionDetails.title,
                                        competitionSummary = current.competitionDetails.description,
                                        difficulty = current.competitionDetails.difficulty,
                                        participants = 0,
                                    ),
                                activeQueueMembershipId = queue.queueMembershipId,
                                message = null,
                            )
                        },
                        onFailure = {
                            current.copy(
                                competitionDetails = current.competitionDetails.copy(joining = false),
                                message = AppMessage.QUEUE_JOIN_FAILED,
                            )
                        },
                    )
                }
            }
        }

        @Suppress("CyclomaticComplexMethod", "LongMethod") // Startup is a single ordered recovery transaction.
        private fun restoreAndCheckBackend() {
            viewModelScope.launch {
                val storedLanguageDeferred = async { preferences.language.first() }
                val onboardingCompleteDeferred = async { preferences.onboardingComplete.first() }
                val authenticationDeviceIdDeferred = async { preferences.authenticationDeviceId() }
                val storedLanguage = storedLanguageDeferred.await()
                val onboardingComplete = onboardingCompleteDeferred.await()
                authenticationDeviceIdDeferred.await()
                if (storedLanguage != null) {
                    mutableState.update {
                        it.copy(
                            selectedLanguage = storedLanguage,
                            onboardingAcknowledged = onboardingComplete,
                        )
                    }
                }

                var readyStatus: com.minduel.api.generated.GetOperationalStatusResponse? = null
                while (readyStatus == null) {
                    val status =
                        try {
                            Result.success(
                                withTimeout(STARTUP_STATUS_TIMEOUT_MILLIS) {
                                    startupUseCases.status(
                                        clientProtocolVersion = CLIENT_PROTOCOL_VERSION,
                                        correlationId = UUID.randomUUID().toString(),
                                    )
                                },
                            )
                        } catch (timeout: TimeoutCancellationException) {
                            Result.failure(timeout)
                        } catch (cancellation: CancellationException) {
                            throw cancellation
                        } catch (failure: Exception) {
                            Result.failure(failure)
                        }
                    val response = status.getOrNull()
                    val backendCanServeApp =
                        response != null &&
                            !response.maintenanceMode &&
                            protocolIsSupported(response.minimumProtocolVersion)
                    if (backendCanServeApp) {
                        readyStatus = response
                    } else {
                        mutableState.update {
                            it.copy(
                                backendReady = false,
                                stage = MinduelStage.LOADING,
                                failureKind = status.exceptionOrNull()?.let(::failureKind),
                            )
                        }
                        delay(STARTUP_RETRY_DELAY_MILLIS)
                    }
                }
                val sessionRestored =
                    if (sessionVault.hasRefreshCredential()) {
                        runCatching {
                            accountUseCases.profile(
                                accessToken = sessionVault.accessToken().orEmpty(),
                                correlationId = UUID.randomUUID().toString(),
                            )
                        }.isSuccess
                    } else {
                        false
                    }
                mutableState.update { current ->
                    current.copy(
                        backendReady = true,
                        stage =
                            when {
                                storedLanguage == null -> MinduelStage.LANGUAGE
                                sessionRestored -> MinduelStage.DISCOVERY
                                onboardingComplete -> MinduelStage.CONSENT
                                else -> MinduelStage.ONBOARDING
                            },
                        selectedLanguage = storedLanguage ?: current.selectedLanguage,
                        failureKind = null,
                    )
                }
                if (onboardingComplete && storedLanguage != null) loadPolicies()
                if (sessionRestored) {
                    sessionVault.load()?.accessToken?.let { recoverPersistedBattle(it) }
                }
            }
        }

        @Suppress("ReturnCount") // Each guard invalidates unsafe local recovery metadata immediately.
        private suspend fun recoverPersistedBattle(accessToken: String) {
            val recovery = matchingUseCases.localBattleRecovery() ?: return
            if (!com.minduel.app.architecture.ProcessRecoveryPolicy
                    .accepts(recovery, System.currentTimeMillis())
            ) {
                matchingUseCases.clearBattleRecovery()
                return
            }
            val snapshot =
                runCatching {
                    matchingUseCases.snapshot(
                        recovery.battleId,
                        recovery.lastAcknowledgedSequence,
                        accessToken,
                        UUID.randomUUID().toString(),
                    )
                }.getOrElse {
                    mutableState.update { state ->
                        state.copy(
                            stage = MinduelStage.RECONNECTING,
                            reconnecting = ReconnectingUiState(false),
                            message = AppMessage.BATTLE_RESTORE_FAILED,
                        )
                    }
                    return
                }
            if (snapshot.state in setOf(BattleSnapshotState.COMPLETED, BattleSnapshotState.CANCELLED)) {
                matchingUseCases.clearBattleRecovery()
                return
            }
            mutableState.update { state ->
                state.copy(
                    stage = MinduelStage.RECONNECTING,
                    activeBattleId = snapshot.battleId,
                    activeSequence = snapshot.sequence,
                    reconnecting = ReconnectingUiState(retrying = true),
                    battle =
                        state.battle.copy(
                            opponentAlias = snapshot.opponent.alias,
                            opponentAvatarId = snapshot.opponent.avatarId,
                            remaining = snapshot.deadline.orEmpty(),
                            phase = snapshot.state.toUiPhase(),
                        ),
                    message = null,
                )
            }
            realtimeClient.restoreCursor(snapshot.sequence)
            realtimeClient.connect(accessToken)
            restoreBattleSnapshot()
        }

        private fun loadPolicies() {
            if (mutableState.value.policiesLoading || mutableState.value.policies.isNotEmpty()) return
            viewModelScope.launch {
                mutableState.update { it.copy(policiesLoading = true, message = null) }
                val result = runCatching { identityUseCases.listPolicies(policyLanguage(), UUID.randomUUID().toString()) }
                mutableState.update {
                    it.copy(
                        policies = result.getOrDefault(emptyList()),
                        policiesLoading = false,
                        message = if (result.isFailure) AppMessage.POLICIES_UNAVAILABLE else null,
                    )
                }
            }
        }

        private suspend fun recordSelectedConsents(accessToken: String) {
            val current = mutableState.value
            check(current.hasCurrentRequiredPolicies()) { "Required consent policies are unavailable" }
            if (current.consentSelection.adult) {
                identityUseCases.recordAdultEligibility(
                    accessToken,
                    UUID.randomUUID().toString(),
                    UUID.randomUUID().toString(),
                )
            }
            val selectedTypes =
                buildSet {
                    if (current.consentSelection.terms) add("TERMS")
                    if (current.consentSelection.privacyCommunity) {
                        add("PRIVACY")
                        add("COMMUNITY_RULES")
                    }
                    if (current.consentSelection.profiling) add("PROFILING")
                    if (current.consentSelection.matching) add("MATCHING_USE")
                    if (current.consentSelection.analytics) add("OPTIONAL_ANALYTICS")
                }
            current.policies.filter { it.type in selectedTypes }.forEach { policy ->
                identityUseCases.recordConsent(
                    RecordConsentRequest(policy.type, policy.version, ConsentRecordDecision.ACCEPT, consentLanguage(), "ANDROID:FIRST_RUN"),
                    accessToken,
                    UUID.randomUUID().toString(),
                    UUID.randomUUID().toString(),
                )
            }
        }

        private fun MinduelAppState.hasCurrentRequiredPolicies(): Boolean {
            val required = policies.filter { it.type in REQUIRED_CONSENT_POLICY_TYPES }
            return required.mapTo(mutableSetOf()) { it.type } == REQUIRED_CONSENT_POLICY_TYPES &&
                required.all { it.mandatory }
        }

        private fun collectRealtime() {
            viewModelScope.launch {
                realtimeClient.events.collect(::onRealtimeEnvelope)
            }
            viewModelScope.launch {
                realtimeClient.gaps.collect { gap ->
                    val accessToken = sessionVault.load()?.accessToken ?: return@collect
                    val activeBattle = mutableState.value.activeBattleId ?: gap.battleId.toString()
                    runCatching {
                        matchingUseCases.snapshot(
                            activeBattle,
                            gap.afterSequence.takeIf { it >= 0 },
                            accessToken,
                            UUID.randomUUID().toString(),
                        )
                    }.onSuccess { snapshot ->
                        realtimeClient.restoreCursor(snapshot.sequence)
                        restoreBattleSnapshot()
                    }.onFailure {
                        mutableState.update { state ->
                            state.copy(stage = MinduelStage.RECONNECTING, reconnecting = ReconnectingUiState(false), message = null)
                        }
                    }
                }
            }
            viewModelScope.launch {
                realtimeClient.connection.collect { connection ->
                    if (mutableState.value.activeBattleId == null) return@collect
                    if (connection != RealtimeConnectionState.CONNECTED) {
                        controlRecoveryPending = true
                        mediaClient?.muteImmediately()
                        mutableState.update {
                            it.copy(stage = MinduelStage.RECONNECTING, reconnecting = ReconnectingUiState(retrying = true))
                        }
                    } else if (controlRecoveryPending) {
                        controlRecoveryPending = false
                        restoreBattleSnapshot()
                    }
                }
            }
        }

        @Suppress("CyclomaticComplexMethod") // Exhaustive event dispatch keeps recipient state changes auditable.
        private fun onRealtimeEnvelope(envelope: RealtimeEnvelope) {
            mutableState.update { current ->
                current.copy(realtime = RealtimeFeatureReducer.reduce(current.realtime, envelope))
            }
            when (val event = envelope.event) {
                is QueueJoinedEvent -> onQueueJoined(event)
                is MatchFoundEvent -> onMatchFound(event)
                is MatchReleasedEvent -> onMatchReleased(event)
                is MediaGrantReadyEvent -> onMediaGrantReady(event)
                is CompetitionOptionsEvent -> onCompetitionOptions(event)
                is CompetitionSelectedEvent -> onCompetitionSelected(event)
                is StateSnapshotEvent -> onStateSnapshot(event)
                is RoundStartedEvent -> onRoundStarted(event)
                is AnswerTurnStartedEvent -> onAnswerTurnStarted(event)
                is AnswerCompletedEvent -> onAnswerCompleted(event)
                is PeerScoreAcceptedEvent -> onPeerScoreAccepted(event)
                is BothScoresLockedEvent -> onBothScoresLocked(event)
                is ScoresRevealedEvent -> onScoresRevealed(event)
                is FairnessResponseAcceptedEvent -> onFairnessAccepted(event)
                is RoundDiscussionStartedEvent -> onDiscussionStarted(event)
                is RoundCompletedEvent -> onRoundCompleted(event)
                is BattleResultReadyEvent -> onBattleResultReady(event)
            }
        }

        private fun onQueueJoined(event: QueueJoinedEvent) {
            mutableState.update { current ->
                current.copy(
                    activeQueueMembershipId = event.queueMembershipId.toString(),
                    randomMatch = current.randomMatch.copy(queueMembershipId = event.queueMembershipId.toString()),
                    activeSequence = event.sequence,
                )
            }
        }

        private fun onMatchReleased(event: MatchReleasedEvent) {
            val current = mutableState.value
            if (current.activeMatchId != null && current.activeMatchId != event.matchId.toString()) return
            mutableState.update {
                it.copy(
                    stage = MinduelStage.DISCOVERY,
                    activeMatchId = null,
                    activeBattleId = null,
                    activeQueueMembershipId = null,
                    activeSequence = event.sequence,
                    matchPreview = MatchPreviewUiState(),
                    randomMatch = RandomMatchUiState(),
                    matchSearch = MatchSearchUiState(),
                    failureKind = if (event.cooldownUntil != null) NetworkFailureKind.COOLDOWN else null,
                )
            }
            closeMedia()
            clearPersistedBattleRecovery()
        }

        private fun clearPersistedBattleRecovery() {
            viewModelScope.launch { matchingUseCases.clearBattleRecovery() }
        }

        @Suppress("ReturnCount") // Media starts only after all grant/session eligibility guards pass.
        private fun onMediaGrantReady(event: MediaGrantReadyEvent) {
            if (!event.grantAvailable || event.battleId.toString() != mutableState.value.activeBattleId) return
            val accessToken = sessionVault.load()?.accessToken ?: return
            val sessionId = sessionVault.loadRefreshCredential()?.sessionId ?: return
            val accountId = authenticatedAccountId ?: return
            val client = mediaClientFactory.create()
            mediaClient?.close()
            mediaClient = client
            observeMedia(client)
            viewModelScope.launch {
                val result =
                    runCatching {
                        val response =
                            matchingUseCases.mediaGrant(
                                event.battleId.toString(),
                                GetMediaGrantRequest(sessionId, CLIENT_PROTOCOL_VERSION, client.e2eePublicKey),
                                accessToken,
                                UUID.randomUUID().toString(),
                                UUID.randomUUID().toString(),
                            )
                        val grant =
                            BattleMediaGrant(
                                response.serverUrl,
                                response.roomName,
                                response.participantToken,
                                OffsetDateTime.parse(response.expiresAt),
                                response.e2eeEnvelope,
                                response.iceServers.map {
                                    BattleMediaGrant.IceServer(it.urls, it.username, it.credential)
                                },
                            )
                        client.connect(event.battleId, accountId, grant)
                        client.muteImmediately()
                    }
                if (result.isFailure) {
                    if (mediaClient === client) mediaClient = null
                    client.close()
                    mutableState.update { it.copy(stage = MinduelStage.RECONNECTING, reconnecting = ReconnectingUiState(false)) }
                }
            }
        }

        private fun closeMedia() {
            mediaStateJob?.cancel()
            mediaStateJob = null
            mediaClient?.close()
            mediaClient = null
            handledMediaReconnectCount = 0
            controlRecoveryPending = false
        }

        private fun observeMedia(client: LiveKitBattleMediaClient) {
            mediaStateJob?.cancel()
            mediaStateJob =
                viewModelScope.launch {
                    client.state.collect { media ->
                        if (mediaClient !== client) return@collect
                        mutableState.update { current ->
                            current.copy(
                                stage =
                                    if (media.connection == MediaConnectionState.RECONNECTING) {
                                        MinduelStage.RECONNECTING
                                    } else {
                                        current.stage
                                    },
                                reconnecting =
                                    if (media.connection == MediaConnectionState.RECONNECTING) {
                                        ReconnectingUiState(retrying = true)
                                    } else {
                                        current.reconnecting
                                    },
                                battle =
                                    current.battle.copy(
                                        muted = media.muted,
                                        microphonePublished = media.microphonePublished,
                                        opponentAudioSubscribed = media.opponentAudioSubscribed,
                                        mediaConnection = media.connection.name,
                                        audioRoute = media.route.name,
                                        mediaQuality = media.quality.name,
                                    ),
                            )
                        }
                        if (media.connection == MediaConnectionState.CONNECTED &&
                            media.reconnectCount > handledMediaReconnectCount
                        ) {
                            handledMediaReconnectCount = media.reconnectCount
                            restoreBattleSnapshot()
                        }
                    }
                }
        }

        override fun onCleared() {
            closeMedia()
            realtimeClient.disconnect()
        }

        private fun onStateSnapshot(event: StateSnapshotEvent) {
            mutableState.update { current ->
                current.copy(
                    stage = MinduelStage.BATTLE,
                    activeBattleId = event.battleId.toString(),
                    activeSequence = event.sequence,
                    reconnecting = ReconnectingUiState(),
                    battle =
                        current.battle.copy(
                            opponentAlias = event.opponentAlias,
                            roundNumber = event.roundNumber ?: current.battle.roundNumber,
                            remaining = event.currentDeadline?.toString().orEmpty(),
                            selectedScore = event.ownSubmittedScore,
                            scoreAccepted =
                                event.ownSubmittedScore != null ||
                                    event.roundPhase == "SCORING" &&
                                    event.participantSubmittedCurrentAction,
                            receivedScore = event.receivedScore,
                            receivedScoreId = event.receivedScoreId?.toString(),
                            fairnessAccepted =
                                event.roundPhase == "FAIRNESS" && event.participantSubmittedCurrentAction,
                            discussionReady =
                                event.roundPhase == "DISCUSSION" && event.participantSubmittedCurrentAction,
                            nextRoundReady =
                                event.roundPhase == "ROUND_READY" && event.participantSubmittedCurrentAction,
                            phase = event.roundPhase.toBattlePhase(event.receivedScore != null),
                            submitting = false,
                        ),
                )
            }
        }

        private fun updateAuthentication(block: AuthenticationUiState.() -> AuthenticationUiState) {
            mutableState.update { it.copy(authentication = it.authentication.block(), message = null) }
        }

        private fun onboardingStage(state: ProviderLoginOnboardingState): MinduelStage =
            when (state) {
                ProviderLoginOnboardingState.REQUIRES_POLICIES -> MinduelStage.CONSENT
                ProviderLoginOnboardingState.REQUIRES_PROFILE -> MinduelStage.PROFILE_SETUP
                ProviderLoginOnboardingState.REQUIRES_ASSESSMENT -> MinduelStage.ASSESSMENT_INTRO
                ProviderLoginOnboardingState.COMPLETE -> MinduelStage.DISCOVERY
            }

        private fun setAuthenticationBusy(busy: Boolean) {
            mutableState.update { it.copy(authentication = it.authentication.copy(busy = busy)) }
        }

        private fun policyLanguage() =
            if (mutableState.value.selectedLanguage ==
                ContentLanguage.ARABIC
            ) {
                PolicyLanguage.ar
            } else {
                PolicyLanguage.en
            }

        private fun magicLinkLanguage() =
            if (mutableState.value.selectedLanguage ==
                ContentLanguage.ARABIC
            ) {
                MagicLinkLanguage.ar
            } else {
                MagicLinkLanguage.en
            }

        private fun consentLanguage() =
            if (mutableState.value.selectedLanguage ==
                ContentLanguage.ARABIC
            ) {
                ConsentLanguage.ar
            } else {
                ConsentLanguage.en
            }

        private fun assessmentLanguage() =
            if (mutableState.value.selectedLanguage ==
                ContentLanguage.ARABIC
            ) {
                AssessmentLanguage.ar
            } else {
                AssessmentLanguage.en
            }

        private fun affinitySummaryLanguage() =
            if (mutableState.value.selectedLanguage ==
                ContentLanguage.ARABIC
            ) {
                AffinitySummaryLanguage.ar
            } else {
                AffinitySummaryLanguage.en
            }

        private fun contentLanguage(): String = if (mutableState.value.selectedLanguage == ContentLanguage.ARABIC) "ar" else "en"

        private fun microphoneReady(): Boolean =
            mutableState.value.microphoneGranted ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

        private fun deviceName(): String = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(128)

        private fun protocolIsSupported(minimum: String): Boolean {
            val required = minimum.substringBefore('.').toIntOrNull() ?: return false
            val current = CLIENT_PROTOCOL_VERSION.substringBefore('.').toInt()
            return current >= required
        }

        private fun failureKind(error: Throwable): NetworkFailureKind = NetworkFailureMapper.classify(error)

        private companion object {
            const val CLIENT_PROTOCOL_VERSION = "1"
            const val REALTIME_SCHEMA_VERSION = "1.0"
            const val NETWORK_CLASS = "MEDIUM"
            const val STARTUP_STATUS_TIMEOUT_MILLIS = 5_000L
            const val STARTUP_RETRY_DELAY_MILLIS = 2_000L
        }
    }

private fun MinduelStage.requiresAuthenticatedSession(): Boolean =
    this !in
        setOf(
            MinduelStage.LOADING,
            MinduelStage.LANGUAGE,
            MinduelStage.ONBOARDING,
            MinduelStage.CONSENT,
            MinduelStage.AUTHENTICATION,
        )

private fun String?.toBattlePhase(hasRevealedScore: Boolean): BattleUiPhase =
    when (this) {
        "NEGOTIATION" -> BattleUiPhase.NEGOTIATION
        "QUESTION" -> BattleUiPhase.QUESTION
        "ANSWER", "ANSWERING" -> BattleUiPhase.ANSWER
        "SCORING" -> BattleUiPhase.SCORING
        "REVEAL" -> if (hasRevealedScore) BattleUiPhase.FAIRNESS else BattleUiPhase.REVEAL
        "FAIRNESS" -> BattleUiPhase.FAIRNESS
        "DISCUSSION" -> BattleUiPhase.DISCUSSION
        "ROUND_READY", "READINESS" -> BattleUiPhase.ROUND_READY
        else -> BattleUiPhase.WAITING
    }

private fun BattleSnapshotState.toUiPhase(): BattleUiPhase =
    when (this) {
        BattleSnapshotState.LOBBY -> BattleUiPhase.WAITING
        BattleSnapshotState.ACTIVE -> BattleUiPhase.QUESTION
        BattleSnapshotState.SCORING -> BattleUiPhase.SCORING
        BattleSnapshotState.COMPLETED, BattleSnapshotState.CANCELLED -> BattleUiPhase.WAITING
    }
private val REQUIRED_CONSENT_POLICY_TYPES: Set<String> =
    setOf("TERMS", "PRIVACY", "COMMUNITY_RULES", "PROFILING", "MATCHING_USE")

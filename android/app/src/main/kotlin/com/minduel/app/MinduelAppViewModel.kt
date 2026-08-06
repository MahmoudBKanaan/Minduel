package com.minduel.app

import android.content.Context
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.util.Patterns
import androidx.lifecycle.ViewModel
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewModelScope
import com.minduel.api.generated.ConsentLanguage
import com.minduel.api.generated.ConsentRecordDecision
import com.minduel.api.generated.AssessmentLanguage
import com.minduel.api.generated.AssessmentItem
import com.minduel.api.generated.AffinitySummaryLanguage
import com.minduel.api.generated.AcceptMatchDecision
import com.minduel.api.generated.CompleteAssessmentRequest
import com.minduel.api.generated.JoinCompetitionQueueRequest
import com.minduel.api.generated.JoinRandomQueueRequest
import com.minduel.api.generated.SaveAssessmentResponseRequest
import com.minduel.api.generated.GetOperationalStatusApi
import com.minduel.api.generated.MagicLinkLanguage
import com.minduel.api.generated.MagicLinkRedeemRequest
import com.minduel.api.generated.MagicLinkRequestRequest
import com.minduel.api.generated.PolicyLanguage
import com.minduel.api.generated.RecordConsentRequest
import com.minduel.api.generated.ConsentRecordDecision.WITHDRAW
import com.minduel.api.generated.CreateAppealRequest
import com.minduel.api.generated.CreateReportRequest
import com.minduel.api.generated.PatchProfileRequest
import com.minduel.api.generated.ProfileMatchingUsePatch
import com.minduel.api.generated.ProfileVisibilityPatch
import com.minduel.api.generated.ReportContextType
import com.minduel.api.generated.RequestDeletionRequest
import com.minduel.api.generated.RequestExportRequest
import com.minduel.core.datastore.MinduelPreferences
import com.minduel.core.model.ContentLanguage
import com.minduel.core.network.ActivePolicy
import com.minduel.core.network.MinduelOnboardingBackend
import com.minduel.core.network.MinduelUserBackend
import com.minduel.core.realtime.command.SubmitPeerScoreCommand
import com.minduel.core.realtime.event.AnswerTurnStartedEvent
import com.minduel.core.realtime.event.MatchFoundEvent
import com.minduel.core.realtime.event.RoundStartedEvent
import com.minduel.core.realtime.event.BattleResultReadyEvent
import com.minduel.core.security.SessionTokens
import com.minduel.core.security.SessionVault
import com.minduel.feature.auth.AuthenticationMode
import com.minduel.feature.auth.AuthenticationUiState
import com.minduel.feature.consent.ConsentChoice
import com.minduel.feature.consent.ConsentSelection
import com.minduel.feature.assessment.AssessmentIntroUiState
import com.minduel.feature.assessment.AssessmentQuestionUiState
import com.minduel.feature.assessment.AssessmentNavigation
import com.minduel.feature.assessment.AffinityResultsUiState
import com.minduel.feature.assessment.AffinitySummaryItem
import com.minduel.feature.discovery.CompetitionDetailsUiState
import com.minduel.feature.discovery.DiscoveryCompetition
import com.minduel.feature.discovery.DiscoveryUiState
import com.minduel.feature.matchmaking.MatchPreviewUiState
import com.minduel.feature.matchmaking.MatchSearchUiState
import com.minduel.feature.matchmaking.RandomMatchUiState
import com.minduel.feature.matchmaking.NetworkQuality
import com.minduel.feature.battle.BattleUiState
import com.minduel.feature.battle.MatchResultUiState
import com.minduel.feature.battle.MatchOutcome
import com.minduel.feature.battle.ReconnectingUiState
import com.minduel.feature.history.HistoryFilter
import com.minduel.feature.history.HistoryItemUi
import com.minduel.feature.history.HistoryUiState
import com.minduel.feature.privacy.PrivacyDataUiState
import com.minduel.feature.profile.FriendProfileUiState
import com.minduel.feature.profile.FriendsTab
import com.minduel.feature.profile.FriendsUiState
import com.minduel.feature.profile.ProfileDestination
import com.minduel.feature.profile.ProfileField
import com.minduel.feature.profile.ProfileOverviewUiState
import com.minduel.feature.profile.ProfileSetupUiState
import com.minduel.feature.safety.AppealUiState
import com.minduel.feature.safety.ReportReason
import com.minduel.feature.safety.ReportUiState
import com.minduel.feature.settings.SettingsDestination
import com.minduel.feature.settings.SettingsUiState
import com.minduel.core.designsystem.MinduelNavigationItem
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import java.time.OffsetDateTime
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal enum class MinduelStage {
    LOADING,
    LANGUAGE,
    ONBOARDING,
    CONSENT,
    AUTHENTICATION,
    PROFILE_SETUP,
    ASSESSMENT_INTRO,
    ASSESSMENT_QUESTION,
    ASSESSMENT_RESULTS,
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
    POLICIES_UNAVAILABLE, REQUIRED_CONSENT, EMAIL_INVALID, TOKEN_REQUIRED, ALIAS_INVALID,
    LINK_SENT, PROVIDER_UNAVAILABLE, AUTHENTICATION_FAILED, AUTHENTICATED,
    PROFILE_REQUIRED, PROFILE_SAVE_FAILED, ASSESSMENT_READY, ASSESSMENT_UNAVAILABLE,
    ASSESSMENT_ANSWER_FAILED, ASSESSMENT_SUMMARY_FAILED, DISCOVERY_FAILED,
    QUEUE_JOINED, QUEUE_JOIN_FAILED, COMPETITION_NOT_JOINABLE,
    QUEUE_CANCEL_FAILED, MATCH_RESPONSE_FAILED, BATTLE_RESTORE_FAILED, SCORE_SUBMIT_FAILED,
    PROFILE_LOAD_FAILED, PROFILE_UPDATE_FAILED, PRIVACY_ACTION_FAILED, PRIVACY_ACTION_COMPLETE,
    HISTORY_LOAD_FAILED, REPORT_SUBMIT_FAILED, REPORT_SUBMITTED, APPEAL_SUBMIT_FAILED,
    APPEAL_SUBMITTED, FEATURE_UNAVAILABLE,
}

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
    val message: AppMessage? = null,
)

@HiltViewModel
@Suppress("LargeClass", "TooManyFunctions") // Application-level coordinator for the prototype navigation state machine.
internal class MinduelAppViewModel @Inject constructor(
    private val statusApi: GetOperationalStatusApi,
    private val onboardingBackend: MinduelOnboardingBackend,
    private val userBackend: MinduelUserBackend,
    private val preferences: MinduelPreferences,
    private val sessionVault: SessionVault,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val mutableState = MutableStateFlow(MinduelAppState())
    val state: StateFlow<MinduelAppState> = mutableState.asStateFlow()

    init {
        restoreAndCheckBackend()
    }

    fun toggleProvisionalLanguage() {
        mutableState.update { current ->
            current.copy(
                selectedLanguage = if (current.selectedLanguage == ContentLanguage.ENGLISH) {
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
                consentSelection = when (choice) {
                    ConsentChoice.ADULT -> value.copy(adult = !value.adult)
                    ConsentChoice.TERMS -> value.copy(terms = !value.terms)
                    ConsentChoice.PRIVACY_COMMUNITY -> value.copy(privacyCommunity = !value.privacyCommunity)
                    ConsentChoice.PROFILING -> value.copy(profiling = !value.profiling)
                    ConsentChoice.MATCHING -> value.copy(matching = !value.matching)
                },
                message = null,
            )
        }
    }

    fun selectAllConsents() {
        mutableState.update { current ->
            val selected = !current.consentSelection.allSelected
            current.copy(consentSelection = ConsentSelection(selected, selected, selected, selected, selected), message = null)
        }
    }

    fun setMicrophoneGranted(granted: Boolean) {
        mutableState.update { it.copy(microphoneGranted = granted) }
    }

    fun continueFromConsent() {
        val current = mutableState.value
        when {
            !current.consentSelection.mandatoryAccepted -> mutableState.update { it.copy(message = AppMessage.REQUIRED_CONSENT) }
            current.policies.isEmpty() -> mutableState.update { it.copy(message = AppMessage.POLICIES_UNAVAILABLE) }
            else -> mutableState.update { it.copy(stage = MinduelStage.AUTHENTICATION, message = null) }
        }
    }

    fun changeAuthenticationMode(mode: AuthenticationMode) {
        mutableState.update { it.copy(authentication = it.authentication.copy(mode = mode, message = null), message = null) }
    }

    fun changeAlias(value: String) = updateAuthentication { copy(alias = value.take(60), message = null) }
    fun changeEmail(value: String) = updateAuthentication { copy(email = value.take(254), message = null) }
    fun changeToken(value: String) = updateAuthentication { copy(token = value.take(4096), message = null) }

    fun requestMagicLink() {
        val email = mutableState.value.authentication.email.trim()
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            mutableState.update { it.copy(message = AppMessage.EMAIL_INVALID) }
            return
        }
        viewModelScope.launch {
            setAuthenticationBusy(true)
            val result = runCatching {
                onboardingBackend.requestMagicLink(
                    MagicLinkRequestRequest(email, magicLinkLanguage(), UUID.randomUUID().toString()),
                    UUID.randomUUID().toString(),
                    UUID.randomUUID().toString(),
                )
            }
            mutableState.update { it.copy(message = if (result.isSuccess) AppMessage.LINK_SENT else AppMessage.AUTHENTICATION_FAILED) }
            setAuthenticationBusy(false)
        }
    }

    fun submitAuthentication() {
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
            val result = runCatching {
                val response = onboardingBackend.redeemMagicLink(
                    MagicLinkRedeemRequest(auth.token.trim(), preferences.getOrCreateInstallationId(), deviceName()),
                    UUID.randomUUID().toString(),
                    UUID.randomUUID().toString(),
                )
                sessionVault.save(SessionTokens(response.accessToken, response.refreshToken, response.sessionId))
                recordSelectedConsents(response.accessToken)
                response
            }
            mutableState.update { current ->
                if (result.isSuccess) {
                    current.copy(
                        stage = MinduelStage.PROFILE_SETUP,
                        profileSetup = current.profileSetup.copy(alias = auth.alias.trim()),
                        message = null,
                    )
                } else {
                    current.copy(message = AppMessage.AUTHENTICATION_FAILED)
                }
            }
            setAuthenticationBusy(false)
        }
    }

    fun providerConfigurationRequired() {
        mutableState.update { it.copy(message = AppMessage.PROVIDER_UNAVAILABLE) }
    }

    fun changeProfileAlias(value: String) {
        val filtered = value.filterNot { it == '\n' || it == '\r' }.take(30)
        mutableState.update { it.copy(profileSetup = it.profileSetup.copy(alias = filtered, message = null), message = null) }
    }

    fun selectAvatar(avatarId: String) {
        mutableState.update { it.copy(profileSetup = it.profileSetup.copy(selectedAvatarId = avatarId, message = null), message = null) }
    }

    fun changeAvatarCataloguePage(page: Int) {
        mutableState.update { it.copy(profileSetup = it.profileSetup.copy(cataloguePage = page.coerceIn(0, 1))) }
    }

    fun backToAuthentication() {
        mutableState.update { it.copy(stage = MinduelStage.AUTHENTICATION, message = null) }
    }

    fun savePublicIdentity() {
        val profile = mutableState.value.profileSetup
        val alias = profile.alias.trim()
        val selectedAvatarId = profile.selectedAvatarId
        if (!alias.matches(Regex("^[\\p{L}\\p{N}_-]{3,30}$")) || selectedAvatarId == null) {
            mutableState.update { it.copy(message = AppMessage.PROFILE_REQUIRED) }
            return
        }
        val accessToken = sessionVault.load()?.accessToken
        if (accessToken == null) {
            mutableState.update { it.copy(message = AppMessage.AUTHENTICATION_FAILED, stage = MinduelStage.AUTHENTICATION) }
            return
        }
        viewModelScope.launch {
            mutableState.update { it.copy(profileSetup = it.profileSetup.copy(busy = true), message = null) }
            val result = runCatching {
                onboardingBackend.updatePublicIdentity(
                    alias = alias,
                    avatarId = selectedAvatarId,
                    accessToken = accessToken,
                    idempotencyKey = UUID.randomUUID().toString(),
                    correlationId = UUID.randomUUID().toString(),
                )
            }
            if (result.isSuccess) {
                mutableState.update { current ->
                    current.copy(
                        stage = if (current.editingExistingProfile) MinduelStage.PROFILE else MinduelStage.ASSESSMENT_INTRO,
                        profileSetup = current.profileSetup.copy(busy = false),
                        profileOverview = current.profileOverview.copy(alias = alias, avatarId = selectedAvatarId),
                        editingExistingProfile = false,
                        message = null,
                    )
                }
            } else {
                mutableState.update { it.copy(profileSetup = it.profileSetup.copy(busy = false), message = AppMessage.PROFILE_SAVE_FAILED) }
            }
        }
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
            val result = runCatching {
                onboardingBackend.getAssessment(assessmentLanguage(), accessToken, UUID.randomUUID().toString())
            }
            mutableState.update { current ->
                result.fold(
                    onSuccess = { assessment ->
                        val nextIndex = AssessmentNavigation.indexForNextOrder(
                            assessment.items.map { it.order },
                            assessment.progress.nextOrder,
                            assessment.progress.answeredItems,
                        )
                        val question = assessment.items.getOrNull(nextIndex)
                        current.copy(
                            assessmentIntro = current.assessmentIntro.copy(
                                totalItems = assessment.totalItems,
                                answeredItems = assessment.progress.answeredItems,
                                loading = false,
                                ready = true,
                            ),
                            assessmentVersionId = assessment.assessmentVersionId,
                            assessmentItems = assessment.items,
                            assessmentIndex = nextIndex,
                            assessmentRevision = assessment.progress.answeredItems.toLong(),
                            assessmentQuestion = AssessmentQuestionUiState(
                                currentOrder = question?.order ?: 1,
                                totalItems = assessment.totalItems,
                                wording = question?.wording.orEmpty(),
                                optionA = question?.optionA.orEmpty(),
                                optionB = question?.optionB.orEmpty(),
                            ),
                            stage = if (assessment.progress.complete) MinduelStage.ASSESSMENT_RESULTS else MinduelStage.ASSESSMENT_QUESTION,
                            message = null,
                        )
                    },
                    onFailure = {
                        current.copy(
                            assessmentIntro = current.assessmentIntro.copy(loading = false, ready = false),
                            message = AppMessage.ASSESSMENT_UNAVAILABLE,
                        )
                    },
                )
            }
            if (result.getOrNull()?.progress?.complete == true) loadAffinitySummary(accessToken)
        }
    }

    fun backFromAssessmentQuestion() {
        val current = mutableState.value
        if (current.assessmentIndex <= 0) {
            mutableState.update { it.copy(stage = MinduelStage.ASSESSMENT_INTRO, message = null) }
            return
        }
        val nextIndex = current.assessmentIndex - 1
        val item = current.assessmentItems[nextIndex]
        mutableState.update {
            it.copy(
                assessmentIndex = nextIndex,
                assessmentQuestion = it.assessmentQuestion.copy(
                    currentOrder = item.order,
                    wording = item.wording,
                    optionA = item.optionA,
                    optionB = item.optionB,
                    message = null,
                    isError = false,
                ),
                message = null,
            )
        }
    }

    @Suppress("ReturnCount")
    fun answerAssessment(answer: Int) {
        if (answer !in 0..1) return
        val current = mutableState.value
        val item = current.assessmentItems.getOrNull(current.assessmentIndex) ?: return
        val versionId = current.assessmentVersionId ?: return
        val accessToken = sessionVault.load()?.accessToken ?: return
        viewModelScope.launch {
            mutableState.update { it.copy(assessmentQuestion = it.assessmentQuestion.copy(busy = true), message = null) }
            val result = runCatching {
                onboardingBackend.saveAssessmentResponse(
                    SaveAssessmentResponseRequest(item.id, versionId, answer, current.assessmentRevision + 1),
                    accessToken,
                    UUID.randomUUID().toString(),
                    UUID.randomUUID().toString(),
                )
            }
            val saved = result.getOrNull()
            if (saved == null) {
                mutableState.update { it.copy(assessmentQuestion = it.assessmentQuestion.copy(busy = false), message = AppMessage.ASSESSMENT_ANSWER_FAILED) }
                return@launch
            }
            if (saved.progress.complete) {
                completeAndLoadSummary(accessToken, versionId, saved.serverRevision)
                return@launch
            }
            val nextIndex = AssessmentNavigation.indexForNextOrder(
                current.assessmentItems.map { it.order },
                saved.progress.nextOrder,
                current.assessmentIndex + 1,
            )
            val next = current.assessmentItems[nextIndex]
            mutableState.update {
                it.copy(
                    assessmentIndex = nextIndex,
                    assessmentRevision = saved.serverRevision,
                    assessmentQuestion = it.assessmentQuestion.copy(
                        currentOrder = next.order,
                        wording = next.wording,
                        optionA = next.optionA,
                        optionB = next.optionB,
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
            mutableState.update { it.copy(stage = MinduelStage.DISCOVERY, discovery = it.discovery.copy(loading = true), message = null) }
            val result = runCatching { onboardingBackend.listCompetitions(contentLanguage(), accessToken, UUID.randomUUID().toString()) }
            mutableState.update { current ->
                result.fold(
                    onSuccess = { response -> current.copy(
                        discovery = DiscoveryUiState(
                            items = response.items.map { item -> DiscoveryCompetition(
                                item.competitionId, item.competitionVersionId, item.title, item.summary,
                                item.category, item.difficulty.name, item.warnings,
                            ) },
                            activityBucket = response.activityBucket.name,
                        ),
                        message = null,
                    ) },
                    onFailure = { current.copy(discovery = current.discovery.copy(loading = false), message = AppMessage.DISCOVERY_FAILED) },
                )
            }
        }
    }

    fun openCompetition(competitionVersionId: String) {
        val accessToken = sessionVault.load()?.accessToken ?: return
        viewModelScope.launch {
            mutableState.update { it.copy(stage = MinduelStage.COMPETITION_DETAILS, competitionDetails = CompetitionDetailsUiState(competitionVersionId = competitionVersionId, loading = true), message = null) }
            val result = runCatching { onboardingBackend.getCompetition(competitionVersionId, contentLanguage(), accessToken, UUID.randomUUID().toString()) }
            mutableState.update { current ->
                result.fold(
                    onSuccess = { detail -> current.copy(
                        competitionDetails = CompetitionDetailsUiState(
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
                    ) },
                    onFailure = { current.copy(competitionDetails = current.competitionDetails.copy(loading = false), message = AppMessage.DISCOVERY_FAILED) },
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
            request = JoinCompetitionQueueRequest(
                current.competitionDetails.competitionVersionId,
                contentLanguage(), CLIENT_PROTOCOL_VERSION, microphoneReady(), NETWORK_CLASS,
            ),
        )
    }

    fun joinRandomQueue() {
        val accessToken = sessionVault.load()?.accessToken ?: return
        if (!microphoneReady()) {
            mutableState.update { it.copy(message = AppMessage.QUEUE_JOIN_FAILED) }
            return
        }
        viewModelScope.launch {
            mutableState.update { it.copy(discovery = it.discovery.copy(queueBusy = true), message = null) }
            val result = runCatching {
                onboardingBackend.joinRandomQueue(
                    JoinRandomQueueRequest(contentLanguage(), CLIENT_PROTOCOL_VERSION, emptyList(), true, NETWORK_CLASS),
                    accessToken, UUID.randomUUID().toString(), UUID.randomUUID().toString(),
                )
            }
            mutableState.update { current ->
                result.fold(
                    onSuccess = { queue ->
                        current.copy(
                            stage = MinduelStage.RANDOM_MATCH,
                            discovery = current.discovery.copy(queueBusy = false),
                            randomMatch = RandomMatchUiState(
                                ownAlias = current.profileSetup.alias,
                                ownAvatarId = current.profileSetup.selectedAvatarId.orEmpty(),
                                queueMembershipId = queue.queueMembershipId,
                                microphoneReady = microphoneReady(),
                                networkQuality = NetworkQuality.GOOD,
                                contentBoundaries = emptyList(),
                            ),
                            matchSearch = MatchSearchUiState(
                                competitionTitle = current.competitionDetails.title,
                                competitionSummary = current.competitionDetails.description,
                                difficulty = current.competitionDetails.difficulty,
                                participants = 1,
                            ),
                            activeQueueMembershipId = queue.queueMembershipId,
                            message = null,
                        )
                    },
                    onFailure = {
                        current.copy(
                            discovery = current.discovery.copy(queueBusy = false),
                            message = AppMessage.QUEUE_JOIN_FAILED,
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
            val result = runCatching {
                onboardingBackend.cancelQueue(accessToken, UUID.randomUUID().toString(), UUID.randomUUID().toString())
            }
            mutableState.update { current ->
                if (result.isSuccess) {
                    current.copy(
                        stage = if (current.stage == MinduelStage.RANDOM_MATCH) {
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

    fun onMatchFound(event: MatchFoundEvent) {
        val current = mutableState.value
        if (current.stage !in setOf(MinduelStage.MATCH_SEARCH, MinduelStage.RANDOM_MATCH) ||
            event.sequence < current.activeSequence
        ) return
        mutableState.update {
            it.copy(
                stage = MinduelStage.MATCH_PREVIEW,
                activeMatchId = event.matchId.toString(),
                activeBattleId = event.battleId.toString(),
                activeOpponentParticipantId = event.safeOpponent.participantId.toString(),
                activeOpponentAvatarId = event.safeOpponent.avatarId,
                activeSequence = event.sequence,
                matchPreview = MatchPreviewUiState(
                    ownAlias = it.profileSetup.alias,
                    ownAvatarId = it.profileSetup.selectedAvatarId.orEmpty(),
                    ownRank = "",
                    opponentAlias = event.safeOpponent.alias,
                    opponentAvatarId = event.safeOpponent.avatarId,
                    opponentRank = "",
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
            val result = runCatching {
                onboardingBackend.respondToMatch(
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

    fun leaveBattleForMainScreen() {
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
            val result = runCatching {
                onboardingBackend.getBattleSnapshot(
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
                            battle = state.battle.copy(
                                ownAlias = state.profileSetup.alias,
                                ownAvatarId = state.profileSetup.selectedAvatarId.orEmpty(),
                                opponentAlias = snapshot.opponent.alias,
                                opponentAvatarId = snapshot.opponent.avatarId,
                                roundNumber = state.battle.roundNumber.coerceIn(1, 10),
                            ),
                            message = null,
                        )
                    },
                    onFailure = {
                        state.copy(
                            reconnecting = ReconnectingUiState(false),
                            message = AppMessage.BATTLE_RESTORE_FAILED,
                        )
                    },
                )
            }
        }
    }

    fun onRoundStarted(event: RoundStartedEvent) {
        val current = mutableState.value
        if (event.battleId.toString() != current.activeBattleId || event.sequence <= current.activeSequence) return
        mutableState.update {
            it.copy(
                stage = MinduelStage.BATTLE,
                activeSequence = event.sequence,
                battle = it.battle.copy(
                    question = event.wording,
                    roundNumber = event.roundNumber,
                    selectedScore = null,
                ),
            )
        }
    }

    fun onAnswerTurnStarted(event: AnswerTurnStartedEvent) {
        val current = mutableState.value
        if (event.battleId.toString() != current.activeBattleId || event.sequence <= current.activeSequence) return
        mutableState.update {
            it.copy(activeSequence = event.sequence, activeAnswerTurnId = event.answerTurnId.toString())
        }
    }

    fun selectBattleScore(score: Int) {
        if (score in 0..10) {
            mutableState.update { it.copy(battle = it.battle.copy(selectedScore = score), message = null) }
        }
    }

    @Suppress("ReturnCount")
    fun submitBattleScore() {
        val current = mutableState.value
        val battleId = current.activeBattleId?.let(UUID::fromString) ?: return
        val answerTurnId = current.activeAnswerTurnId?.let(UUID::fromString) ?: return
        val score = current.battle.selectedScore ?: return
        val command = SubmitPeerScoreCommand(
            schemaVersion = REALTIME_SCHEMA_VERSION,
            clientCommandId = UUID.randomUUID(),
            battleId = battleId,
            expectedSequence = current.activeSequence,
            sentAt = OffsetDateTime.now(),
            roundNumber = current.battle.roundNumber,
            answerTurnId = answerTurnId,
            score = score,
        )
        mutableState.update {
            it.copy(
                battle = it.battle.copy(submitting = true),
                pendingRealtimeCommand = command.toJsonString(),
                message = null,
            )
        }
    }

    fun toggleBattleMute() {
        mutableState.update { it.copy(battle = it.battle.copy(muted = !it.battle.muted)) }
    }

    fun showSafetyAction() {
        mutableState.update {
            it.copy(
                stage = MinduelStage.REPORT,
                report = ReportUiState(
                    battleId = it.activeBattleId.orEmpty(),
                    targetParticipantId = it.activeOpponentParticipantId.orEmpty(),
                    participantAlias = it.battle.opponentAlias,
                    battleLabel = it.competitionDetails.title,
                ),
            )
        }
    }

    fun onBattleResultReady(event: BattleResultReadyEvent) {
        val current = mutableState.value
        if (event.battleId.toString() != current.activeBattleId || event.sequence <= current.activeSequence) return
        mutableState.update {
            it.copy(
                stage = MinduelStage.MATCH_RESULT,
                activeSequence = event.sequence,
                matchResult = MatchResultUiState(
                    battleId = event.battleId.toString(),
                    outcome = MatchOutcome.valueOf(event.outcome),
                    ownAlias = event.participantAlias,
                    ownAvatarId = it.profileSetup.selectedAvatarId.orEmpty(),
                    opponentAlias = event.opponentAlias,
                    opponentAvatarId = it.activeOpponentAvatarId.orEmpty(),
                    ownAdjustedScore = event.participantAdjustedScore,
                    opponentAdjustedScore = event.opponentAdjustedScore,
                    experienceAward = event.experienceAward,
                    title = event.title,
                ),
            )
        }
    }

    fun navigateMain(item: MinduelNavigationItem) {
        when (item) {
            MinduelNavigationItem.DISCOVER, MinduelNavigationItem.MATCH -> showDiscovery()
            MinduelNavigationItem.COMMUNITY -> showFriends()
            MinduelNavigationItem.HISTORY -> showHistory()
            MinduelNavigationItem.PROFILE -> showProfile()
        }
    }

    fun showProfile() {
        val accessToken = sessionVault.load()?.accessToken ?: return
        viewModelScope.launch {
            mutableState.update { it.copy(stage = MinduelStage.PROFILE, profileOverview = it.profileOverview.copy(loading = true), message = null) }
            val result = runCatching { userBackend.getProfile(accessToken, UUID.randomUUID().toString()) }
            mutableState.update { current ->
                result.fold(
                    onSuccess = { profile -> current.copy(
                        profileOverview = ProfileOverviewUiState(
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
                    ) },
                    onFailure = { current.copy(profileOverview = current.profileOverview.copy(loading = false), message = AppMessage.PROFILE_LOAD_FAILED) },
                )
            }
        }
    }

    fun editProfileAlias() {
        val current = mutableState.value
        mutableState.update {
            it.copy(
                stage = MinduelStage.PROFILE_SETUP,
                profileSetup = it.profileSetup.copy(alias = current.profileOverview.alias, selectedAvatarId = current.profileOverview.avatarId),
                editingExistingProfile = true,
                message = null,
            )
        }
    }

    fun setProfileVisibility(field: ProfileField, visible: Boolean) {
        if (field == ProfileField.ALIAS) return
        val request = PatchProfileRequest(visibility = when (field) {
            ProfileField.BIO -> ProfileVisibilityPatch(bio = visible)
            ProfileField.REGION -> ProfileVisibilityPatch(countryBand = visible)
            ProfileField.EDUCATION -> ProfileVisibilityPatch(educationBand = visible)
            ProfileField.INTERESTS -> ProfileVisibilityPatch(interests = visible)
            ProfileField.ALIAS -> return
        })
        patchProfile(request)
    }

    fun setProfileInterestsForMatching(enabled: Boolean) = patchProfile(
        PatchProfileRequest(matchingUse = ProfileMatchingUsePatch(interests = enabled)),
    )

    private fun patchProfile(request: PatchProfileRequest) {
        val accessToken = sessionVault.load()?.accessToken ?: return
        viewModelScope.launch {
            mutableState.update { it.copy(profileOverview = it.profileOverview.copy(loading = true), message = null) }
            val result = runCatching { userBackend.patchProfile(request, accessToken, UUID.randomUUID().toString(), UUID.randomUUID().toString()) }
            if (result.isSuccess) showProfile() else mutableState.update { it.copy(profileOverview = it.profileOverview.copy(loading = false), message = AppMessage.PROFILE_UPDATE_FAILED) }
        }
    }

    fun showSettings() {
        mutableState.update {
            it.copy(
                stage = MinduelStage.SETTINGS,
                settings = SettingsUiState(
                    languageLabel = it.selectedLanguage.wireName,
                    versionName = BuildConfig.VERSION_NAME,
                ),
            )
        }
    }

    fun showProfileDestination(destination: ProfileDestination) {
        when (destination) {
            ProfileDestination.ASSESSMENTS -> mutableState.update { it.copy(stage = MinduelStage.ASSESSMENT_RESULTS) }
            ProfileDestination.PRIVACY -> showPrivacy()
            ProfileDestination.HISTORY -> showHistory()
            ProfileDestination.SETTINGS -> showSettings()
        }
    }

    fun showSettingsDestination(destination: SettingsDestination) {
        when (destination) {
            SettingsDestination.LANGUAGE -> mutableState.update { it.copy(stage = MinduelStage.LANGUAGE, changingLanguageFromSettings = true) }
            SettingsDestination.PRIVACY -> showPrivacy()
            SettingsDestination.ACCOUNT -> showProfile()
            else -> mutableState.update { it.copy(message = AppMessage.FEATURE_UNAVAILABLE) }
        }
    }

    fun setHistoryFilter(filter: HistoryFilter) {
        mutableState.update { it.copy(history = it.history.copy(selectedFilter = filter)) }
    }

    fun showHistory(loadMore: Boolean = false) {
        val accessToken = sessionVault.load()?.accessToken ?: return
        viewModelScope.launch {
            val cursor = if (loadMore) mutableState.value.history.nextCursor else null
            if (loadMore && cursor == null) return@launch
            mutableState.update { current -> current.copy(stage = MinduelStage.HISTORY, history = current.history.copy(loading = !loadMore, loadingMore = loadMore), message = null) }
            val result = runCatching { userBackend.getHistory(contentLanguage(), cursor, accessToken, UUID.randomUUID().toString()) }
            mutableState.update { current -> result.fold(
                onSuccess = { response ->
                    val mapped = response.items.map { item -> HistoryItemUi(
                        item.battleId, item.date, item.competition.title, item.opponentAlias,
                        when (item.outcome.name) { "WIN" -> HistoryFilter.WIN; "LOSS" -> HistoryFilter.LOSS; else -> HistoryFilter.DRAW },
                        item.rawOwnScore, item.adjustedOwnScore,
                    ) }
                    current.copy(history = current.history.copy(items = if (loadMore) current.history.items + mapped else mapped, loading = false, loadingMore = false, nextCursor = response.nextCursor), message = null)
                },
                onFailure = { current.copy(history = current.history.copy(loading = false, loadingMore = false), message = AppMessage.HISTORY_LOAD_FAILED) },
            ) }
        }
    }

    fun openHistoryBattle(battleId: String) {
        val item = mutableState.value.history.items.firstOrNull { it.battleId == battleId } ?: return
        mutableState.update { it.copy(matchResult = MatchResultUiState(battleId = item.battleId, outcome = when (item.outcome) { HistoryFilter.WIN -> MatchOutcome.WIN; HistoryFilter.LOSS -> MatchOutcome.LOSS; else -> MatchOutcome.DRAW }, ownAlias = it.profileOverview.alias, opponentAlias = item.opponentAlias.orEmpty(), ownAdjustedScore = item.adjustedScore), stage = MinduelStage.MATCH_RESULT) }
    }

    fun showFriends() {
        mutableState.update { it.copy(stage = MinduelStage.FRIENDS, friends = FriendsUiState(), message = null) }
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

    fun openFriend(participantId: String) {
        val friend = mutableState.value.friends.items.firstOrNull { it.participantId == participantId }
        mutableState.update { it.copy(stage = MinduelStage.FRIEND_PROFILE, friendProfile = FriendProfileUiState(friend = friend)) }
    }

    fun toggleFriendMenu() {
        mutableState.update { it.copy(friendProfile = it.friendProfile.copy(menuExpanded = !it.friendProfile.menuExpanded)) }
    }

    fun showFriendReport() {
        val friend = mutableState.value.friendProfile.friend ?: return
        mutableState.update {
            it.copy(
                stage = MinduelStage.REPORT,
                report = ReportUiState(
                    targetParticipantId = friend.participantId,
                    participantAlias = friend.alias,
                ),
            )
        }
    }

    fun closeOverlay() {
        mutableState.update {
            it.copy(
                stage = when {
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
            val result = runCatching { userBackend.createReport(
                CreateReportRequest(
                    reasonCode = when (reason) { ReportReason.HARASSMENT -> "HARASSMENT"; ReportReason.SPAM -> "SPAM"; ReportReason.IMPERSONATION -> "IMPERSONATION"; ReportReason.CHEATING, ReportReason.OTHER -> "OTHER" },
                    contextType = if (current.report.battleId.isBlank()) ReportContextType.PROFILE else ReportContextType.BATTLE,
                    battleId = current.report.battleId.ifBlank { null },
                    targetParticipantId = current.report.targetParticipantId,
                    note = current.report.note,
                    blockAlso = current.report.blockAlso,
                ),
                accessToken, UUID.randomUUID().toString(), UUID.randomUUID().toString(),
            ) }
            mutableState.update { it.copy(report = it.report.copy(submitting = false, submitted = result.isSuccess), message = if (result.isSuccess) AppMessage.REPORT_SUBMITTED else AppMessage.REPORT_SUBMIT_FAILED) }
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
        mutableState.update { it.copy(stage = MinduelStage.APPEAL, appeal = AppealUiState(moderationActionId, decisionDate, reasonCategory, sanction, if (moderationActionId.isBlank()) "" else "Eligible", deadline, eligible = moderationActionId.isNotBlank())) }
    }

    fun saveAppealDraft() {
        mutableState.update { it.copy(appeal = it.appeal.copy(draftSaved = true)) }
    }

    @Suppress("ComplexCondition")
    fun submitAppeal() {
        val current = mutableState.value
        val accessToken = sessionVault.load()?.accessToken ?: return
        if (!current.appeal.eligible || current.appeal.statement.isBlank() || current.appeal.submitting || current.appeal.submitted) return
        viewModelScope.launch {
            mutableState.update { it.copy(appeal = it.appeal.copy(submitting = true), message = null) }
            val result = runCatching { userBackend.createAppeal(CreateAppealRequest(current.appeal.moderationActionId, current.appeal.statement), accessToken, UUID.randomUUID().toString(), UUID.randomUUID().toString()) }
            mutableState.update { it.copy(appeal = it.appeal.copy(submitting = false, submitted = result.isSuccess), message = if (result.isSuccess) AppMessage.APPEAL_SUBMITTED else AppMessage.APPEAL_SUBMIT_FAILED) }
        }
    }

    fun showPrivacy() {
        val accessToken = sessionVault.load()?.accessToken ?: return
        viewModelScope.launch {
            mutableState.update { it.copy(stage = MinduelStage.PRIVACY, privacy = it.privacy.copy(loading = true), message = null) }
            val profile = runCatching { userBackend.getProfile(accessToken, UUID.randomUUID().toString()) }
            val deletion = runCatching { userBackend.getDeletionStatus(accessToken, UUID.randomUUID().toString()) }.getOrNull()
            mutableState.update { current -> profile.fold(
                onSuccess = { value -> current.copy(privacy = current.privacy.copy(matchingEnabled = value.matchingSettings.affinityVector, deletionStatus = deletion?.status?.name, loading = false), message = null) },
                onFailure = { current.copy(privacy = current.privacy.copy(loading = false), message = AppMessage.PRIVACY_ACTION_FAILED) },
            ) }
        }
    }

    fun setPrivacyMatching(enabled: Boolean) {
        val accessToken = sessionVault.load()?.accessToken ?: return
        viewModelScope.launch {
            mutableState.update { it.copy(privacy = it.privacy.copy(submitting = true), message = null) }
            val result = runCatching { userBackend.patchProfile(PatchProfileRequest(matchingUse = ProfileMatchingUsePatch(affinityVector = enabled)), accessToken, UUID.randomUUID().toString(), UUID.randomUUID().toString()) }
            mutableState.update { it.copy(privacy = it.privacy.copy(matchingEnabled = if (result.isSuccess) enabled else it.privacy.matchingEnabled, submitting = false), message = if (result.isFailure) AppMessage.PRIVACY_ACTION_FAILED else null) }
        }
    }

    fun setPrivacyAnalytics(enabled: Boolean) {
        val accessToken = sessionVault.load()?.accessToken ?: return
        val policy = mutableState.value.policies.firstOrNull { it.type == "ANALYTICS" }
        if (policy == null) { mutableState.update { it.copy(message = AppMessage.FEATURE_UNAVAILABLE) }; return }
        viewModelScope.launch {
            mutableState.update { it.copy(privacy = it.privacy.copy(submitting = true), message = null) }
            val result = runCatching { onboardingBackend.recordConsent(RecordConsentRequest(policy.type, policy.version, if (enabled) ConsentRecordDecision.ACCEPT else WITHDRAW, consentLanguage(), "ANDROID:PRIVACY_SETTINGS"), accessToken, UUID.randomUUID().toString(), UUID.randomUUID().toString()) }
            mutableState.update { it.copy(privacy = it.privacy.copy(analyticsEnabled = if (result.isSuccess) enabled else it.privacy.analyticsEnabled, submitting = false), message = if (result.isFailure) AppMessage.PRIVACY_ACTION_FAILED else null) }
        }
    }

    fun showPrivacyExport() {
        mutableState.update { it.copy(privacy = it.privacy.copy(showExportDialog = true)) }
    }

    fun showPrivacyDeletion() {
        mutableState.update { it.copy(privacy = it.privacy.copy(showDeletionDialog = true)) }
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
            val result = runCatching { userBackend.requestExport(RequestExportRequest(recentAuthenticationToken = current.privacy.recentAuthenticationToken), accessToken, UUID.randomUUID().toString(), UUID.randomUUID().toString()) }
            mutableState.update { it.copy(privacy = it.privacy.copy(exportStatus = result.getOrNull()?.status, submitting = false, showExportDialog = false, recentAuthenticationToken = ""), message = if (result.isSuccess) AppMessage.PRIVACY_ACTION_COMPLETE else AppMessage.PRIVACY_ACTION_FAILED) }
        }
    }

    fun requestAccountDeletion() {
        val current = mutableState.value
        val accessToken = sessionVault.load()?.accessToken ?: return
        if (current.privacy.submitting || current.privacy.recentAuthenticationToken.isBlank()) return
        viewModelScope.launch {
            mutableState.update { it.copy(privacy = it.privacy.copy(submitting = true), message = null) }
            val result = runCatching { userBackend.requestDeletion(RequestDeletionRequest(recentAuthenticationToken = current.privacy.recentAuthenticationToken), accessToken, UUID.randomUUID().toString(), UUID.randomUUID().toString()) }
            mutableState.update { it.copy(privacy = it.privacy.copy(deletionStatus = result.getOrNull()?.status, submitting = false, showDeletionDialog = false, recentAuthenticationToken = ""), message = if (result.isSuccess) AppMessage.PRIVACY_ACTION_COMPLETE else AppMessage.PRIVACY_ACTION_FAILED) }
        }
    }

    fun backToProfile() {
        showProfile()
    }

    fun backToDiscoveryFromMain() {
        mutableState.update { it.copy(stage = MinduelStage.DISCOVERY) }
    }

    private suspend fun completeAndLoadSummary(accessToken: String, versionId: String, revision: Long) {
        mutableState.update { it.copy(assessmentQuestion = it.assessmentQuestion.copy(busy = true), message = null) }
        val completed = runCatching {
            onboardingBackend.completeAssessment(
                CompleteAssessmentRequest(versionId, revision),
                accessToken,
                UUID.randomUUID().toString(),
                UUID.randomUUID().toString(),
            )
        }
        if (completed.isFailure) {
            mutableState.update { it.copy(assessmentQuestion = it.assessmentQuestion.copy(busy = false), message = AppMessage.ASSESSMENT_ANSWER_FAILED) }
            return
        }
        loadAffinitySummary(accessToken)
    }

    private suspend fun loadAffinitySummary(accessToken: String) {
        mutableState.update { it.copy(stage = MinduelStage.ASSESSMENT_RESULTS, affinityResults = it.affinityResults.copy(loading = true), message = null) }
        val result = runCatching {
            onboardingBackend.getAffinitySummary(affinitySummaryLanguage(), accessToken, UUID.randomUUID().toString())
        }
        mutableState.update { current ->
            result.fold(
                onSuccess = { summary -> current.copy(
                    affinityResults = AffinityResultsUiState(
                        totalItems = current.assessmentIntro.totalItems,
                        sections = summary.summarySections.map { AffinitySummaryItem(it.id, it.title, it.body) },
                        confidenceBand = summary.confidenceBand.name,
                        qualityNotice = summary.qualityNotice,
                        matchingUse = summary.matchingUse,
                        retakeAllowedAt = summary.retakeAllowedAt,
                    ),
                    message = null,
                ) },
                onFailure = { current.copy(affinityResults = current.affinityResults.copy(loading = false), message = AppMessage.ASSESSMENT_SUMMARY_FAILED) },
            )
        }
    }

    private fun joinQueue(request: JoinCompetitionQueueRequest) {
        val accessToken = sessionVault.load()?.accessToken ?: return
        if (!request.microphoneReady) {
            mutableState.update { it.copy(message = AppMessage.QUEUE_JOIN_FAILED) }
            return
        }
        viewModelScope.launch {
            mutableState.update { it.copy(competitionDetails = it.competitionDetails.copy(joining = true), message = null) }
            val result = runCatching {
                onboardingBackend.joinCompetitionQueue(
                    request, accessToken, UUID.randomUUID().toString(), UUID.randomUUID().toString(),
                )
            }
            mutableState.update { current ->
                result.fold(
                    onSuccess = { queue ->
                        current.copy(
                            stage = MinduelStage.MATCH_SEARCH,
                            competitionDetails = current.competitionDetails.copy(joining = false),
                            matchSearch = MatchSearchUiState(
                                competitionTitle = current.competitionDetails.title,
                                competitionSummary = current.competitionDetails.description,
                                difficulty = current.competitionDetails.difficulty,
                                participants = 1,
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

    private fun restoreAndCheckBackend() {
        viewModelScope.launch {
            val storedLanguage = preferences.language.first()
            val onboardingComplete = preferences.onboardingComplete.first()
            if (storedLanguage != null) {
                mutableState.update {
                    it.copy(
                        selectedLanguage = storedLanguage,
                        onboardingAcknowledged = onboardingComplete,
                    )
                }
            }

            val status = runCatching {
                statusApi.getOperationalStatus(
                    clientProtocolVersion = CLIENT_PROTOCOL_VERSION,
                    correlationId = UUID.randomUUID().toString(),
                )
            }
            delay(MINIMUM_SPLASH_MILLIS)

            val backendAllowsStartup = status.fold(
                onSuccess = { response ->
                    !response.maintenanceMode && protocolIsSupported(response.minimumProtocolVersion)
                },
                // First-run education remains available offline. Live features perform their own
                // server-authoritative checks before queueing or battle admission.
                onFailure = { true },
            )
            if (backendAllowsStartup) {
                mutableState.update { current ->
                    current.copy(
                        backendReady = status.isSuccess,
                        stage = when {
                            storedLanguage == null -> MinduelStage.LANGUAGE
                            onboardingComplete -> MinduelStage.CONSENT
                            else -> MinduelStage.ONBOARDING
                        },
                        selectedLanguage = storedLanguage ?: ContentLanguage.ARABIC,
                    )
                }
                if (onboardingComplete && storedLanguage != null) loadPolicies()
            }
        }
    }

    private fun loadPolicies() {
        if (mutableState.value.policiesLoading) return
        viewModelScope.launch {
            mutableState.update { it.copy(policiesLoading = true, message = null) }
            val result = runCatching { onboardingBackend.listPolicies(policyLanguage(), UUID.randomUUID().toString()) }
            mutableState.update { it.copy(policies = result.getOrDefault(emptyList()), policiesLoading = false, message = if (result.isFailure) AppMessage.POLICIES_UNAVAILABLE else null) }
        }
    }

    private suspend fun recordSelectedConsents(accessToken: String) {
        val current = mutableState.value
        val selectedTypes = buildSet {
            if (current.consentSelection.terms) add("TERMS")
            if (current.consentSelection.privacyCommunity) { add("PRIVACY"); add("COMMUNITY_RULES") }
            if (current.consentSelection.profiling) add("PROFILING")
            if (current.consentSelection.matching) add("MATCHING_USE")
        }
        current.policies.filter { it.type in selectedTypes }.forEach { policy ->
            onboardingBackend.recordConsent(
                RecordConsentRequest(policy.type, policy.version, ConsentRecordDecision.ACCEPT, consentLanguage(), "ANDROID:FIRST_RUN"),
                accessToken,
                UUID.randomUUID().toString(),
                UUID.randomUUID().toString(),
            )
        }
    }

    private fun updateAuthentication(block: AuthenticationUiState.() -> AuthenticationUiState) {
        mutableState.update { it.copy(authentication = it.authentication.block(), message = null) }
    }

    private fun setAuthenticationBusy(busy: Boolean) = updateAuthentication { copy(busy = busy) }
    private fun policyLanguage() = if (mutableState.value.selectedLanguage == ContentLanguage.ARABIC) PolicyLanguage.ar else PolicyLanguage.en
    private fun magicLinkLanguage() = if (mutableState.value.selectedLanguage == ContentLanguage.ARABIC) MagicLinkLanguage.ar else MagicLinkLanguage.en
    private fun consentLanguage() = if (mutableState.value.selectedLanguage == ContentLanguage.ARABIC) ConsentLanguage.ar else ConsentLanguage.en
    private fun assessmentLanguage() = if (mutableState.value.selectedLanguage == ContentLanguage.ARABIC) AssessmentLanguage.ar else AssessmentLanguage.en
    private fun affinitySummaryLanguage() = if (mutableState.value.selectedLanguage == ContentLanguage.ARABIC) AffinitySummaryLanguage.ar else AffinitySummaryLanguage.en
    private fun contentLanguage(): String = if (mutableState.value.selectedLanguage == ContentLanguage.ARABIC) "ar" else "en"
    private fun microphoneReady(): Boolean = mutableState.value.microphoneGranted ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    private fun deviceName(): String = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(128)

    private fun protocolIsSupported(minimum: String): Boolean {
        val required = minimum.substringBefore('.').toIntOrNull() ?: return false
        val current = CLIENT_PROTOCOL_VERSION.substringBefore('.').toInt()
        return current >= required
    }

    private companion object {
        const val CLIENT_PROTOCOL_VERSION = "1"
        const val REALTIME_SCHEMA_VERSION = "1.0"
        const val NETWORK_CLASS = "MEDIUM"
        const val MINIMUM_SPLASH_MILLIS = 1_600L
    }
}

package com.minduel.app.architecture

import com.minduel.api.generated.AcceptMatchDecision
import com.minduel.api.generated.AcceptMatchResponse
import com.minduel.api.generated.AffinitySummaryLanguage
import com.minduel.api.generated.AssessmentLanguage
import com.minduel.api.generated.CancelQueueResponse
import com.minduel.api.generated.CompleteAssessmentRequest
import com.minduel.api.generated.CompleteAssessmentResponse
import com.minduel.api.generated.CreateAppealRequest
import com.minduel.api.generated.CreateAppealResponse
import com.minduel.api.generated.CreateBlockRequest
import com.minduel.api.generated.CreateBlockResponse
import com.minduel.api.generated.CreateReportRequest
import com.minduel.api.generated.CreateReportResponse
import com.minduel.api.generated.DeleteBlockResponse
import com.minduel.api.generated.DeleteSessionResponse
import com.minduel.api.generated.GetAffinitySummaryResponse
import com.minduel.api.generated.GetAssessmentResponse
import com.minduel.api.generated.GetBattleSnapshotResponse
import com.minduel.api.generated.GetCompetitionResponse
import com.minduel.api.generated.GetDeletionStatusResponse
import com.minduel.api.generated.GetHistoryResponse
import com.minduel.api.generated.GetMediaGrantRequest
import com.minduel.api.generated.GetMediaGrantResponse
import com.minduel.api.generated.GetNotificationPreferencesResponse
import com.minduel.api.generated.GetOperationalStatusApi
import com.minduel.api.generated.GetOperationalStatusResponse
import com.minduel.api.generated.GetProfileResponse
import com.minduel.api.generated.JoinCompetitionQueueRequest
import com.minduel.api.generated.JoinCompetitionQueueResponse
import com.minduel.api.generated.JoinRandomQueueRequest
import com.minduel.api.generated.JoinRandomQueueResponse
import com.minduel.api.generated.ListCompetitionsResponse
import com.minduel.api.generated.ListSessionsResponse
import com.minduel.api.generated.MagicLinkRedeemRequest
import com.minduel.api.generated.MagicLinkRedeemResponse
import com.minduel.api.generated.MagicLinkRequestRequest
import com.minduel.api.generated.MagicLinkRequestResponse
import com.minduel.api.generated.PatchNotificationPreferencesRequest
import com.minduel.api.generated.PatchNotificationPreferencesResponse
import com.minduel.api.generated.PatchProfileRequest
import com.minduel.api.generated.PolicyLanguage
import com.minduel.api.generated.ProviderLoginRequest
import com.minduel.api.generated.ProviderLoginResponse
import com.minduel.api.generated.RecordConsentRequest
import com.minduel.api.generated.RecordConsentResponse
import com.minduel.api.generated.RequestDeletionRequest
import com.minduel.api.generated.RequestDeletionResponse
import com.minduel.api.generated.RequestExportRequest
import com.minduel.api.generated.RequestExportResponse
import com.minduel.api.generated.SaveAssessmentResponseRequest
import com.minduel.api.generated.SaveAssessmentResponseResponse
import com.minduel.core.network.ActivePolicy
import com.minduel.core.network.MinduelOnboardingBackend
import com.minduel.core.network.MinduelUserBackend
import com.minduel.core.network.PublicIdentityResult
import javax.inject.Inject
import javax.inject.Singleton

/** Data boundary for the public/onboarding-to-battle participant API. */
@Singleton
@Suppress("TooManyFunctions") // Cohesive transport facade; feature logic remains in use cases.
internal class ParticipantJourneyRepository
    @Inject
    constructor(
        private val remote: MinduelOnboardingBackend,
    ) {
        suspend fun operationalPolicies(
            language: PolicyLanguage,
            correlationId: String,
        ): List<ActivePolicy> = remote.listPolicies(language, correlationId)

        suspend fun requestEmailCode(
            email: String,
            purpose: String,
            language: String,
        ) = remote.requestEmailCode(email, purpose, language)

        suspend fun authenticateEmail(
            action: String,
            request: com.minduel.core.network.EmailAccountRequest,
        ) = remote.authenticateEmail(action, request)

        suspend fun requestMagicLink(
            request: MagicLinkRequestRequest,
            idempotencyKey: String,
            correlationId: String,
        ): MagicLinkRequestResponse = remote.requestMagicLink(request, idempotencyKey, correlationId)

        suspend fun takeLocalMagicLinkToken(
            email: String,
            redirectNonce: String,
            correlationId: String,
        ): String = remote.takeLocalMagicLinkToken(email, redirectNonce, correlationId)

        suspend fun redeemMagicLink(
            request: MagicLinkRedeemRequest,
            idempotencyKey: String,
            correlationId: String,
        ): MagicLinkRedeemResponse = remote.redeemMagicLink(request, idempotencyKey, correlationId)

        suspend fun providerLogin(
            request: ProviderLoginRequest,
            idempotencyKey: String,
            correlationId: String,
        ): ProviderLoginResponse = remote.providerLogin(request, idempotencyKey, correlationId)

        suspend fun recordConsent(
            request: RecordConsentRequest,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ): RecordConsentResponse = remote.recordConsent(request, accessToken, idempotencyKey, correlationId)

        suspend fun recordAdultEligibility(
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ) = remote.recordAdultEligibility(accessToken, idempotencyKey, correlationId)

        suspend fun uploadProfileAvatar(bytes: ByteArray, accessToken: String) = remote.uploadProfileAvatar(bytes, accessToken)
        suspend fun profileAvatarImage(id: String, accessToken: String) = remote.profileAvatarImage(id, accessToken)

        suspend fun updatePublicIdentity(
            alias: String,
            avatarId: String,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ): PublicIdentityResult = remote.updatePublicIdentity(alias, avatarId, accessToken, idempotencyKey, correlationId)

        suspend fun isAliasAvailable(
            alias: String,
            accessToken: String,
            correlationId: String,
        ): Boolean = remote.isAliasAvailable(alias, accessToken, correlationId)

        suspend fun assessment(
            language: AssessmentLanguage,
            accessToken: String,
            correlationId: String,
        ): GetAssessmentResponse = remote.getAssessment(language, accessToken, correlationId)

        suspend fun saveAssessmentResponse(
            request: SaveAssessmentResponseRequest,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ): SaveAssessmentResponseResponse = remote.saveAssessmentResponse(request, accessToken, idempotencyKey, correlationId)

        suspend fun completeAssessment(
            request: CompleteAssessmentRequest,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ): CompleteAssessmentResponse = remote.completeAssessment(request, accessToken, idempotencyKey, correlationId)

        suspend fun affinitySummary(
            language: AffinitySummaryLanguage,
            accessToken: String,
            correlationId: String,
        ): GetAffinitySummaryResponse = remote.getAffinitySummary(language, accessToken, correlationId)

        suspend fun competitions(
            language: String,
            search: String?,
            accessToken: String,
            correlationId: String,
        ): ListCompetitionsResponse = remote.listCompetitions(language, search, accessToken, correlationId)

        suspend fun competition(
            competitionVersionId: String,
            language: String,
            accessToken: String,
            correlationId: String,
        ): GetCompetitionResponse = remote.getCompetition(competitionVersionId, language, accessToken, correlationId)

        suspend fun joinCompetitionQueue(
            request: JoinCompetitionQueueRequest,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ): JoinCompetitionQueueResponse = remote.joinCompetitionQueue(request, accessToken, idempotencyKey, correlationId)

        suspend fun joinRandomQueue(
            request: JoinRandomQueueRequest,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ): JoinRandomQueueResponse = remote.joinRandomQueue(request, accessToken, idempotencyKey, correlationId)

        suspend fun cancelQueue(
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ): CancelQueueResponse = remote.cancelQueue(accessToken, idempotencyKey, correlationId)

        suspend fun respondToMatch(
            matchId: String,
            decision: AcceptMatchDecision,
            expectedLeaseVersion: Long,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ): AcceptMatchResponse =
            remote.respondToMatch(
                matchId,
                decision,
                expectedLeaseVersion,
                accessToken,
                idempotencyKey,
                correlationId,
            )

        suspend fun battleSnapshot(
            battleId: String,
            afterSequence: Long?,
            accessToken: String,
            correlationId: String,
        ): GetBattleSnapshotResponse = remote.getBattleSnapshot(battleId, afterSequence, accessToken, correlationId)

        suspend fun mediaGrant(
            battleId: String,
            request: GetMediaGrantRequest,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ): GetMediaGrantResponse = remote.getMediaGrant(battleId, request, accessToken, idempotencyKey, correlationId)
    }

/** Data boundary for authenticated participant profile, history, safety and privacy APIs. */
@Singleton
@Suppress("TooManyFunctions") // Cohesive account transport facade; it contains no feature state.
internal class ParticipantAccountRepository
    @Inject
    constructor(
        private val remote: MinduelUserBackend,
    ) {
        suspend fun profile(
            accessToken: String,
            correlationId: String,
        ): GetProfileResponse = remote.getProfile(accessToken, correlationId)

        suspend fun patchProfile(
            request: PatchProfileRequest,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ): GetProfileResponse = remote.patchProfile(request, accessToken, idempotencyKey, correlationId)

        suspend fun history(
            language: String,
            cursor: String?,
            accessToken: String,
            correlationId: String,
        ): GetHistoryResponse = remote.getHistory(language, cursor, accessToken, correlationId)

        suspend fun createReport(
            request: CreateReportRequest,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ): CreateReportResponse = remote.createReport(request, accessToken, idempotencyKey, correlationId)

        suspend fun createBlock(
            request: CreateBlockRequest,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ): CreateBlockResponse = remote.createBlock(request, accessToken, idempotencyKey, correlationId)

        suspend fun createAppeal(
            request: CreateAppealRequest,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ): CreateAppealResponse = remote.createAppeal(request, accessToken, idempotencyKey, correlationId)

        suspend fun deletionStatus(
            accessToken: String,
            correlationId: String,
        ): GetDeletionStatusResponse = remote.getDeletionStatus(accessToken, correlationId)

        suspend fun requestExport(
            request: RequestExportRequest,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ): RequestExportResponse = remote.requestExport(request, accessToken, idempotencyKey, correlationId)

        suspend fun requestDeletion(
            request: RequestDeletionRequest,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ): RequestDeletionResponse = remote.requestDeletion(request, accessToken, idempotencyKey, correlationId)

        suspend fun sessions(
            accessToken: String,
            correlationId: String,
        ): ListSessionsResponse = remote.listSessions(accessToken, correlationId)

        suspend fun deleteSession(
            sessionId: String,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ): DeleteSessionResponse = remote.deleteSession(sessionId, accessToken, idempotencyKey, correlationId)

        suspend fun notificationPreferences(
            accessToken: String,
            correlationId: String,
        ): GetNotificationPreferencesResponse = remote.notificationPreferences(accessToken, correlationId)

        suspend fun patchNotificationPreferences(
            request: PatchNotificationPreferencesRequest,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ): PatchNotificationPreferencesResponse = remote.patchNotificationPreferences(request, accessToken, idempotencyKey, correlationId)

        suspend fun deleteBlock(
            blockId: String,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ): DeleteBlockResponse = remote.deleteBlock(blockId, accessToken, idempotencyKey, correlationId)
    }

/** Repository boundary for operational startup checks. */
@Singleton
internal class OperationalStatusRepository
    @Inject
    constructor(
        private val remote: GetOperationalStatusApi,
    ) {
        suspend fun status(
            clientProtocolVersion: String,
            correlationId: String,
        ): GetOperationalStatusResponse = remote.getOperationalStatus(clientProtocolVersion, correlationId)
    }

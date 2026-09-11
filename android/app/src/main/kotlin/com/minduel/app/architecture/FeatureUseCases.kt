package com.minduel.app.architecture

import com.minduel.api.generated.AcceptMatchDecision
import com.minduel.api.generated.AffinitySummaryLanguage
import com.minduel.api.generated.AssessmentLanguage
import com.minduel.api.generated.CompleteAssessmentRequest
import com.minduel.api.generated.CreateAppealRequest
import com.minduel.api.generated.CreateBlockRequest
import com.minduel.api.generated.CreateReportRequest
import com.minduel.api.generated.JoinCompetitionQueueRequest
import com.minduel.api.generated.JoinRandomQueueRequest
import com.minduel.api.generated.MagicLinkRedeemRequest
import com.minduel.api.generated.MagicLinkRequestRequest
import com.minduel.api.generated.PatchNotificationPreferencesRequest
import com.minduel.api.generated.PatchProfileRequest
import com.minduel.api.generated.PolicyLanguage
import com.minduel.api.generated.ProviderLoginRequest
import com.minduel.api.generated.RecordConsentRequest
import com.minduel.api.generated.RequestDeletionRequest
import com.minduel.api.generated.RequestExportRequest
import com.minduel.api.generated.SaveAssessmentResponseRequest
import javax.inject.Inject

internal class StartupUseCases
    @Inject
    constructor(
        private val repository: OperationalStatusRepository,
    ) {
        suspend fun status(
            clientProtocolVersion: String,
            correlationId: String,
        ) = repository.status(clientProtocolVersion, correlationId)
    }

internal class IdentityUseCases
    @Inject
    constructor(
        private val repository: ParticipantJourneyRepository,
    ) {
        suspend fun listPolicies(
            language: PolicyLanguage,
            correlationId: String,
        ) = repository.operationalPolicies(language, correlationId)

        suspend fun requestEmailCode(
            email: String,
            purpose: String,
            language: String,
        ) = repository.requestEmailCode(email, purpose, language)

        suspend fun authenticateEmail(
            action: String,
            request: com.minduel.core.network.EmailAccountRequest,
        ) = repository.authenticateEmail(action, request)

        suspend fun requestMagicLink(
            request: MagicLinkRequestRequest,
            idempotencyKey: String,
            correlationId: String,
        ) = repository.requestMagicLink(request, idempotencyKey, correlationId)

        suspend fun takeLocalMagicLinkToken(
            email: String,
            redirectNonce: String,
            correlationId: String,
        ) = repository.takeLocalMagicLinkToken(email, redirectNonce, correlationId)

        suspend fun redeemMagicLink(
            request: MagicLinkRedeemRequest,
            idempotencyKey: String,
            correlationId: String,
        ) = repository.redeemMagicLink(request, idempotencyKey, correlationId)

        suspend fun providerLogin(
            request: ProviderLoginRequest,
            idempotencyKey: String,
            correlationId: String,
        ) = repository.providerLogin(request, idempotencyKey, correlationId)

        suspend fun recordConsent(
            request: RecordConsentRequest,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ) = repository.recordConsent(request, accessToken, idempotencyKey, correlationId)

        suspend fun recordAdultEligibility(
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ) = repository.recordAdultEligibility(accessToken, idempotencyKey, correlationId)

        suspend fun uploadProfileAvatar(bytes: ByteArray, accessToken: String) = repository.uploadProfileAvatar(bytes, accessToken)
        suspend fun profileAvatarImage(id: String, accessToken: String) = repository.profileAvatarImage(id, accessToken)

        suspend fun updatePublicIdentity(
            alias: String,
            avatarId: String,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ) = repository.updatePublicIdentity(alias, avatarId, accessToken, idempotencyKey, correlationId)

        suspend fun isAliasAvailable(
            alias: String,
            accessToken: String,
            correlationId: String,
        ) = repository.isAliasAvailable(alias, accessToken, correlationId)
    }

internal class AssessmentUseCases
    @Inject
    constructor(
        private val repository: ParticipantJourneyRepository,
        private val localPersistence: LocalParticipantPersistence,
    ) {
        suspend fun assessment(
            language: AssessmentLanguage,
            accessToken: String,
            correlationId: String,
        ) = repository.assessment(language, accessToken, correlationId)

        suspend fun localDraft() = localPersistence.loadAssessmentDraft()

        suspend fun saveResponse(
            request: SaveAssessmentResponseRequest,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ) = repository.saveAssessmentResponse(request, accessToken, idempotencyKey, correlationId).also { response ->
            localPersistence.recordAssessmentAnswer(
                assessmentVersionId = request.assessmentVersionId,
                itemId = response.itemId,
                answer = response.answer,
                serverRevision = response.serverRevision,
            )
        }

        suspend fun complete(
            request: CompleteAssessmentRequest,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ) = repository.completeAssessment(request, accessToken, idempotencyKey, correlationId).also {
            localPersistence.clearAssessmentDraft()
        }

        suspend fun summary(
            language: AffinitySummaryLanguage,
            accessToken: String,
            correlationId: String,
        ) = repository.affinitySummary(language, accessToken, correlationId)
    }

internal class MatchingUseCases
    @Inject
    constructor(
        private val repository: ParticipantJourneyRepository,
        private val localPersistence: LocalParticipantPersistence,
    ) {
        suspend fun localBattleRecovery() = localPersistence.loadBattleRecovery()

        suspend fun clearBattleRecovery() = localPersistence.clearBattleRecovery()

        suspend fun competitions(
            language: String,
            search: String?,
            accessToken: String,
            correlationId: String,
        ) = repository.competitions(language, search, accessToken, correlationId)

        suspend fun competition(
            competitionVersionId: String,
            language: String,
            accessToken: String,
            correlationId: String,
        ) = repository.competition(competitionVersionId, language, accessToken, correlationId)

        suspend fun joinCompetition(
            request: JoinCompetitionQueueRequest,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ) = repository.joinCompetitionQueue(request, accessToken, idempotencyKey, correlationId)

        suspend fun joinRandom(
            request: JoinRandomQueueRequest,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ) = repository.joinRandomQueue(request, accessToken, idempotencyKey, correlationId)

        suspend fun cancel(
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ) = repository.cancelQueue(accessToken, idempotencyKey, correlationId)

        suspend fun respond(
            matchId: String,
            decision: AcceptMatchDecision,
            expectedLeaseVersion: Long,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ) = repository.respondToMatch(
            matchId,
            decision,
            expectedLeaseVersion,
            accessToken,
            idempotencyKey,
            correlationId,
        )

        suspend fun snapshot(
            battleId: String,
            afterSequence: Long?,
            accessToken: String,
            correlationId: String,
        ) = repository.battleSnapshot(battleId, afterSequence, accessToken, correlationId).also { snapshot ->
            localPersistence.recordBattleRecovery(snapshot.battleId, snapshot.sequence)
        }

        suspend fun mediaGrant(
            battleId: String,
            request: com.minduel.api.generated.GetMediaGrantRequest,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ) = repository.mediaGrant(battleId, request, accessToken, idempotencyKey, correlationId)
    }

@Suppress("TooManyFunctions") // Thin typed use-case facade grouped around one account repository.
internal class AccountUseCases
    @Inject
    constructor(
        private val repository: ParticipantAccountRepository,
    ) {
        suspend fun profile(
            accessToken: String,
            correlationId: String,
        ) = repository.profile(accessToken, correlationId)

        suspend fun patchProfile(
            request: PatchProfileRequest,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ) = repository.patchProfile(request, accessToken, idempotencyKey, correlationId)

        suspend fun history(
            language: String,
            cursor: String?,
            accessToken: String,
            correlationId: String,
        ) = repository.history(language, cursor, accessToken, correlationId)

        suspend fun report(
            request: CreateReportRequest,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ) = repository.createReport(request, accessToken, idempotencyKey, correlationId)

        suspend fun block(
            request: CreateBlockRequest,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ) = repository.createBlock(request, accessToken, idempotencyKey, correlationId)

        suspend fun appeal(
            request: CreateAppealRequest,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ) = repository.createAppeal(request, accessToken, idempotencyKey, correlationId)

        suspend fun deletionStatus(
            accessToken: String,
            correlationId: String,
        ) = repository.deletionStatus(accessToken, correlationId)

        suspend fun requestExport(
            request: RequestExportRequest,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ) = repository.requestExport(request, accessToken, idempotencyKey, correlationId)

        suspend fun requestDeletion(
            request: RequestDeletionRequest,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ) = repository.requestDeletion(request, accessToken, idempotencyKey, correlationId)

        suspend fun sessions(
            accessToken: String,
            correlationId: String,
        ) = repository.sessions(accessToken, correlationId)

        suspend fun deleteSession(
            sessionId: String,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ) = repository.deleteSession(sessionId, accessToken, idempotencyKey, correlationId)

        suspend fun notificationPreferences(
            accessToken: String,
            correlationId: String,
        ) = repository.notificationPreferences(accessToken, correlationId)

        suspend fun patchNotificationPreferences(
            request: PatchNotificationPreferencesRequest,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ) = repository.patchNotificationPreferences(request, accessToken, idempotencyKey, correlationId)

        suspend fun deleteBlock(
            blockId: String,
            accessToken: String,
            idempotencyKey: String,
            correlationId: String,
        ) = repository.deleteBlock(blockId, accessToken, idempotencyKey, correlationId)
    }

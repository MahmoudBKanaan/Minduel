package com.minduel.core.network

import com.minduel.api.generated.AcceptMatchDecision
import com.minduel.api.generated.AcceptMatchResponse
import com.minduel.api.generated.AcceptMatchState
import com.minduel.api.generated.AffinityConfidenceBand
import com.minduel.api.generated.AffinitySummaryLanguage
import com.minduel.api.generated.AffinitySummarySection
import com.minduel.api.generated.AssessmentItem
import com.minduel.api.generated.AssessmentLanguage
import com.minduel.api.generated.AssessmentProgress
import com.minduel.api.generated.AssessmentQualityState
import com.minduel.api.generated.BattleParticipantState
import com.minduel.api.generated.BattleSnapshotState
import com.minduel.api.generated.CancelQueueResponse
import com.minduel.api.generated.CatalogueActivityBucket
import com.minduel.api.generated.CompetitionDifficulty
import com.minduel.api.generated.CompetitionSummary
import com.minduel.api.generated.CompleteAssessmentRequest
import com.minduel.api.generated.CompleteAssessmentResponse
import com.minduel.api.generated.ConsentRecordDecision
import com.minduel.api.generated.GetAffinitySummaryResponse
import com.minduel.api.generated.GetAssessmentResponse
import com.minduel.api.generated.GetBattleSnapshotResponse
import com.minduel.api.generated.GetCompetitionResponse
import com.minduel.api.generated.GetMediaGrantRequest
import com.minduel.api.generated.GetMediaGrantResponse
import com.minduel.api.generated.JoinCompetitionQueueRequest
import com.minduel.api.generated.JoinCompetitionQueueResponse
import com.minduel.api.generated.JoinRandomQueueRequest
import com.minduel.api.generated.JoinRandomQueueResponse
import com.minduel.api.generated.ListCompetitionsResponse
import com.minduel.api.generated.MagicLinkRedeemRequest
import com.minduel.api.generated.MagicLinkRedeemResponse
import com.minduel.api.generated.MagicLinkRequestRequest
import com.minduel.api.generated.MagicLinkRequestResponse
import com.minduel.api.generated.MediaIceServer
import com.minduel.api.generated.PolicyLanguage
import com.minduel.api.generated.ProviderLoginOnboardingState
import com.minduel.api.generated.ProviderLoginRequest
import com.minduel.api.generated.ProviderLoginResponse
import com.minduel.api.generated.RecordConsentRequest
import com.minduel.api.generated.RecordConsentResponse
import com.minduel.api.generated.SafeBattleOpponent
import com.minduel.api.generated.SaveAssessmentResponseRequest
import com.minduel.api.generated.SaveAssessmentResponseResponse
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import java.io.IOException
import java.net.URI

@Suppress("TooManyFunctions") // Cohesive transport façade for the onboarding-to-battle API flow.
public class MinduelOnboardingBackend private constructor(
    private val service: OnboardingWireService,
) {
    public suspend fun listPolicies(
        language: PolicyLanguage,
        correlationId: String,
    ): List<ActivePolicy> {
        val payload = service.listPolicies(language.name, correlationId).successfulBody()
        val policies =
            payload.jsonObject.getValue("policies").jsonArray.map { element ->
                val item = element.jsonObject
                ActivePolicy(
                    type = item.getValue("type").jsonPrimitive.content,
                    version = item.getValue("version").jsonPrimitive.content,
                    title = item.getValue("title").jsonPrimitive.content,
                    body = item.getValue("body").jsonPrimitive.content,
                    mandatory = item.getValue("mandatory").jsonPrimitive.boolean,
                    publishedAt = item.getValue("publishedAt").jsonPrimitive.content,
                    hash = item.getValue("hash").jsonPrimitive.content,
                )
            }
        return policies
    }

    public suspend fun requestEmailCode(
        email: String,
        purpose: String,
        language: String,
    ): EmailCodeChallenge {
        val payload =
            service
                .requestEmailCode(
                    jsonBody("email" to email, "purpose" to purpose, "language" to language),
                ).successfulBody()
                .jsonObject
        return EmailCodeChallenge(
            payload.getValue("challengeId").jsonPrimitive.content,
            payload.getValue("cooldownSeconds").jsonPrimitive.int,
            payload.getValue("expiresInSeconds").jsonPrimitive.int,
            payload["localDevelopmentCode"]?.jsonPrimitive?.content?.takeIf { it.matches(Regex("[0-9]{6}")) },
        )
    }

    public suspend fun authenticateEmail(
        action: String,
        request: EmailAccountRequest,
    ): MagicLinkRedeemResponse {
        require(action in setOf("register", "password/login", "password/reset"))
        val body = jsonBody(*request.fields(action).toTypedArray())
        val payload = service.authenticateEmail(action, body).successfulBody().jsonObject
        return MagicLinkRedeemResponse(
            payload.getValue("accountId").jsonPrimitive.content,
            payload.getValue("accessToken").jsonPrimitive.content,
            payload.getValue("accessTokenExpiresAt").jsonPrimitive.content,
            payload.getValue("refreshToken").jsonPrimitive.content,
            payload.getValue("sessionId").jsonPrimitive.content,
            ProviderLoginOnboardingState.valueOf(payload.getValue("onboardingState").jsonPrimitive.content),
        )
    }

    public suspend fun requestMagicLink(
        request: MagicLinkRequestRequest,
        idempotencyKey: String,
        correlationId: String,
    ): MagicLinkRequestResponse {
        val body =
            jsonBody(
                "email" to request.email,
                "language" to request.language.name,
                "redirectNonce" to request.redirectNonce,
            )
        val payload = service.requestMagicLink(body, idempotencyKey, correlationId).successfulBody().jsonObject
        return MagicLinkRequestResponse(
            accepted = payload.getValue("accepted").jsonPrimitive.boolean,
            cooldownSeconds = payload.getValue("cooldownSeconds").jsonPrimitive.int,
        )
    }

    /** Consumes the locally captured token. This endpoint exists only in local backend profiles. */
    public suspend fun takeLocalMagicLinkToken(
        email: String,
        redirectNonce: String,
        correlationId: String,
    ): String =
        service
            .takeLocalMagicLinkToken(email, redirectNonce, correlationId)
            .successfulBody()
            .jsonObject
            .getValue("token")
            .jsonPrimitive
            .content

    public suspend fun redeemMagicLink(
        request: MagicLinkRedeemRequest,
        idempotencyKey: String,
        correlationId: String,
    ): MagicLinkRedeemResponse {
        val body = jsonBody("token" to request.token, "deviceId" to request.deviceId, "deviceName" to request.deviceName)
        val payload = service.redeemMagicLink(body, idempotencyKey, correlationId).successfulBody().jsonObject
        return MagicLinkRedeemResponse(
            accountId = payload.getValue("accountId").jsonPrimitive.content,
            accessToken = payload.getValue("accessToken").jsonPrimitive.content,
            accessTokenExpiresAt = payload.getValue("accessTokenExpiresAt").jsonPrimitive.content,
            refreshToken = payload.getValue("refreshToken").jsonPrimitive.content,
            sessionId = payload.getValue("sessionId").jsonPrimitive.content,
            onboardingState = ProviderLoginOnboardingState.valueOf(payload.getValue("onboardingState").jsonPrimitive.content),
        )
    }

    public suspend fun providerLogin(
        request: ProviderLoginRequest,
        idempotencyKey: String,
        correlationId: String,
    ): ProviderLoginResponse {
        val body =
            jsonBody(
                "provider" to request.provider.name,
                "assertion" to request.assertion,
                "nonce" to request.nonce,
                "deviceId" to request.deviceId,
                "deviceName" to request.deviceName,
                "language" to request.language.name,
            )
        val payload = service.providerLogin(body, idempotencyKey, correlationId).successfulBody().jsonObject
        return ProviderLoginResponse(
            accountId = payload.getValue("accountId").jsonPrimitive.content,
            accessToken = payload.getValue("accessToken").jsonPrimitive.content,
            accessTokenExpiresAt = payload.getValue("accessTokenExpiresAt").jsonPrimitive.content,
            refreshToken = payload.getValue("refreshToken").jsonPrimitive.content,
            sessionId = payload.getValue("sessionId").jsonPrimitive.content,
            onboardingState = ProviderLoginOnboardingState.valueOf(payload.getValue("onboardingState").jsonPrimitive.content),
            requiredPolicyVersions =
                payload.getValue("requiredPolicyVersions").jsonObject.mapValues { (_, value) -> value.jsonPrimitive.content },
        )
    }

    public suspend fun recordConsent(
        request: RecordConsentRequest,
        accessToken: String,
        idempotencyKey: String,
        correlationId: String,
    ): RecordConsentResponse {
        val body =
            jsonBody(
                "consentType" to request.consentType,
                "policyVersion" to request.policyVersion,
                "decision" to request.decision.name,
                "language" to request.language.name,
                "evidenceContext" to request.evidenceContext,
            )
        val payload = service.recordConsent(body, "Bearer $accessToken", idempotencyKey, correlationId).successfulBody().jsonObject
        return RecordConsentResponse(
            consentId = payload.getValue("consentId").jsonPrimitive.content,
            consentType = payload.getValue("consentType").jsonPrimitive.content,
            decision = ConsentRecordDecision.valueOf(payload.getValue("decision").jsonPrimitive.content),
            effectiveAt = payload.getValue("effectiveAt").jsonPrimitive.content,
        )
    }

    public suspend fun recordAdultEligibility(
        accessToken: String,
        idempotencyKey: String,
        correlationId: String,
    ) {
        service
            .recordAdultEligibility(
                JsonObject(mapOf("eligible" to JsonPrimitive(true))).toString().toRequestBody(JsonMediaType),
                "Bearer $accessToken",
                idempotencyKey,
                correlationId,
            ).successfulBody()
    }

    public suspend fun uploadProfileAvatar(bytes: ByteArray, accessToken: String): String {
        val payload = service.uploadProfileAvatar(bytes.toRequestBody("image/jpeg".toMediaType()), "Bearer $accessToken").successfulBody().jsonObject
        return payload.getValue("avatarId").jsonPrimitive.content
    }

    public suspend fun profileAvatarImage(id: String, accessToken: String): ByteArray? {
        val response = service.profileAvatarImage(id, "Bearer $accessToken")
        if (response.code() == 404) return null
        if (!response.isSuccessful) throw retrofit2.HttpException(response)
        return response.body()?.use { it.bytes() }
    }

    public suspend fun updatePublicIdentity(
        alias: String,
        avatarId: String,
        accessToken: String,
        idempotencyKey: String,
        correlationId: String,
    ): PublicIdentityResult {
        val body =
            JsonObject(
                mapOf(
                    "alias" to JsonPrimitive(alias),
                    "avatarId" to JsonPrimitive(avatarId),
                ),
            ).toString().toRequestBody(JsonMediaType)
        val payload =
            service
                .patchProfile(body, "Bearer $accessToken", idempotencyKey, correlationId)
                .successfulBody()
                .jsonObject
        return PublicIdentityResult(
            alias = payload.getValue("alias").jsonPrimitive.content,
            avatarId = payload.getValue("avatarId").jsonPrimitive.content,
            version =
                payload
                    .getValue("version")
                    .jsonPrimitive.content
                    .toLong(),
        )
    }

    public suspend fun isAliasAvailable(
        alias: String,
        accessToken: String,
        correlationId: String,
    ): Boolean =
        service
            .aliasAvailability(alias, "Bearer $accessToken", correlationId)
            .successfulBody()
            .jsonObject
            .getValue("available")
            .jsonPrimitive.boolean

    public suspend fun getAssessment(
        language: AssessmentLanguage,
        accessToken: String,
        correlationId: String,
    ): GetAssessmentResponse {
        val payload =
            service
                .getAssessment(language.name, "Bearer $accessToken", correlationId)
                .successfulBody()
                .jsonObject
        val progressPayload = payload.getValue("progress").jsonObject
        return GetAssessmentResponse(
            assessmentVersionId = payload.getValue("assessmentVersionId").jsonPrimitive.content,
            totalItems = payload.getValue("totalItems").jsonPrimitive.int,
            progress = parseAssessmentProgress(progressPayload),
            items =
                payload.getValue("items").jsonArray.map { element ->
                    val item = element.jsonObject
                    AssessmentItem(
                        id = item.getValue("id").jsonPrimitive.content,
                        order = item.getValue("order").jsonPrimitive.int,
                        wording = item.getValue("wording").jsonPrimitive.content,
                        optionA = item.getValue("optionA").jsonPrimitive.content,
                        optionB = item.getValue("optionB").jsonPrimitive.content,
                        dimensionId = item["dimensionId"]?.jsonPrimitive?.int ?: (item.getValue("order").jsonPrimitive.int - 1) / 4 + 1,
                        savedAnswer = item["savedAnswer"]?.takeUnless { it is JsonNull }?.jsonPrimitive?.int,
                        contentLanguage = item["contentLanguage"]?.jsonPrimitive?.content ?: "en",
                    )
                },
        )
    }

    public suspend fun saveAssessmentResponse(
        request: SaveAssessmentResponseRequest,
        accessToken: String,
        idempotencyKey: String,
        correlationId: String,
    ): SaveAssessmentResponseResponse {
        val body =
            JsonObject(
                mapOf(
                    "itemId" to JsonPrimitive(request.itemId),
                    "assessmentVersionId" to JsonPrimitive(request.assessmentVersionId),
                    "answer" to JsonPrimitive(request.answer),
                    "clientRevision" to JsonPrimitive(request.clientRevision),
                ),
            ).toString().toRequestBody(JsonMediaType)
        val payload =
            service
                .saveAssessmentResponse(request.itemId, body, "Bearer $accessToken", idempotencyKey, correlationId)
                .successfulBody()
                .jsonObject
        return SaveAssessmentResponseResponse(
            itemId = payload.getValue("itemId").jsonPrimitive.content,
            answer = payload.getValue("answer").jsonPrimitive.int,
            savedAt = payload.getValue("savedAt").jsonPrimitive.content,
            serverRevision = payload.getValue("serverRevision").jsonPrimitive.long,
            progress = parseAssessmentProgress(payload.getValue("progress").jsonObject),
        )
    }

    public suspend fun completeAssessment(
        request: CompleteAssessmentRequest,
        accessToken: String,
        idempotencyKey: String,
        correlationId: String,
    ): CompleteAssessmentResponse {
        val body =
            JsonObject(
                mapOf(
                    "assessmentVersionId" to JsonPrimitive(request.assessmentVersionId),
                    "expectedRevision" to JsonPrimitive(request.expectedRevision),
                ),
            ).toString().toRequestBody(JsonMediaType)
        val payload =
            service
                .completeAssessment(body, "Bearer $accessToken", idempotencyKey, correlationId)
                .successfulBody()
                .jsonObject
        return CompleteAssessmentResponse(
            vectorVersionId = payload.getValue("vectorVersionId").jsonPrimitive.content,
            qualityState = AssessmentQualityState.valueOf(payload.getValue("qualityState").jsonPrimitive.content),
            completedAt = payload.getValue("completedAt").jsonPrimitive.content,
            matchingEligible = payload.getValue("matchingEligible").jsonPrimitive.boolean,
        )
    }

    public suspend fun getAffinitySummary(
        language: AffinitySummaryLanguage,
        accessToken: String,
        correlationId: String,
    ): GetAffinitySummaryResponse {
        val payload =
            service
                .getAffinitySummary(language.name, "Bearer $accessToken", correlationId)
                .successfulBody()
                .jsonObject
        return GetAffinitySummaryResponse(
            vectorVersionId = payload.getValue("vectorVersionId").jsonPrimitive.content,
            summarySections =
                payload.getValue("summarySections").jsonArray.map { element ->
                    val section = element.jsonObject
                    AffinitySummarySection(
                        id = section.getValue("id").jsonPrimitive.content,
                        title = section.getValue("title").jsonPrimitive.content,
                        body = section.getValue("body").jsonPrimitive.content,
                    )
                },
            confidenceBand = AffinityConfidenceBand.valueOf(payload.getValue("confidenceBand").jsonPrimitive.content),
            qualityNotice = payload.getValue("qualityNotice").jsonPrimitive.content,
            matchingUse = payload.getValue("matchingUse").jsonPrimitive.boolean,
            retakeAllowedAt = payload["retakeAllowedAt"]?.takeUnless { it is JsonNull }?.jsonPrimitive?.content,
        )
    }

    public suspend fun listCompetitions(
        language: String,
        search: String?,
        accessToken: String,
        correlationId: String,
    ): ListCompetitionsResponse {
        val payload =
            service
                .listCompetitions(language, 100, search, "Bearer $accessToken", correlationId)
                .successfulBody()
                .jsonObject
        return ListCompetitionsResponse(
            items =
                payload.getValue("items").jsonArray.map { element ->
                    val item = element.jsonObject
                    CompetitionSummary(
                        competitionId = item.getValue("competitionId").jsonPrimitive.content,
                        competitionVersionId = item.getValue("competitionVersionId").jsonPrimitive.content,
                        title = item.getValue("title").jsonPrimitive.content,
                        summary = item.getValue("summary").jsonPrimitive.content,
                        category = item.getValue("category").jsonPrimitive.content,
                        difficulty = CompetitionDifficulty.valueOf(item.getValue("difficulty").jsonPrimitive.content),
                        warnings = item.getValue("warnings").jsonArray.map { it.jsonPrimitive.content },
                    )
                },
            nextCursor = payload["nextCursor"]?.takeUnless { it is JsonNull }?.jsonPrimitive?.content,
            activityBucket = CatalogueActivityBucket.valueOf(payload.getValue("activityBucket").jsonPrimitive.content),
        )
    }

    public suspend fun getCompetition(
        competitionVersionId: String,
        language: String,
        accessToken: String,
        correlationId: String,
    ): GetCompetitionResponse {
        val payload =
            service
                .getCompetition(competitionVersionId, language, "Bearer $accessToken", correlationId)
                .successfulBody()
                .jsonObject
        return GetCompetitionResponse(
            id = payload.getValue("id").jsonPrimitive.content,
            conceptualId = payload.getValue("conceptualId").jsonPrimitive.content,
            version = payload.getValue("version").jsonPrimitive.int,
            title = payload.getValue("title").jsonPrimitive.content,
            description = payload.getValue("description").jsonPrimitive.content,
            examples = payload.getValue("examples").jsonArray.map { it.jsonPrimitive.content },
            difficulty = CompetitionDifficulty.valueOf(payload.getValue("difficulty").jsonPrimitive.content),
            duration = payload.getValue("duration").jsonPrimitive.int,
            warnings = payload.getValue("warnings").jsonArray.map { it.jsonPrimitive.content },
            activityBucket = CatalogueActivityBucket.valueOf(payload.getValue("activityBucket").jsonPrimitive.content),
            joinable = payload.getValue("joinable").jsonPrimitive.boolean,
        )
    }

    public suspend fun joinCompetitionQueue(
        request: JoinCompetitionQueueRequest,
        accessToken: String,
        idempotencyKey: String,
        correlationId: String,
    ): JoinCompetitionQueueResponse {
        val body =
            jsonObjectBody(
                "competitionVersionId" to JsonPrimitive(request.competitionVersionId),
                "language" to JsonPrimitive(request.language),
                "protocolVersion" to JsonPrimitive(request.protocolVersion),
                "microphoneReady" to JsonPrimitive(request.microphoneReady),
                "networkClass" to JsonPrimitive(request.networkClass),
            )
        val payload =
            service
                .joinCompetitionQueue(body, "Bearer $accessToken", idempotencyKey, correlationId)
                .successfulBody()
                .jsonObject
        return JoinCompetitionQueueResponse(
            queueMembershipId = payload.getValue("queueMembershipId").jsonPrimitive.content,
            joinedAt = payload.getValue("joinedAt").jsonPrimitive.content,
            partition = payload.getValue("partition").jsonPrimitive.content,
            status = payload.getValue("status").jsonPrimitive.content,
        )
    }

    public suspend fun joinRandomQueue(
        request: JoinRandomQueueRequest,
        accessToken: String,
        idempotencyKey: String,
        correlationId: String,
    ): JoinRandomQueueResponse {
        val body =
            jsonObjectBody(
                "language" to JsonPrimitive(request.language),
                "protocolVersion" to JsonPrimitive(request.protocolVersion),
                "contentBoundaries" to JsonArray(request.contentBoundaries.map(::JsonPrimitive)),
                "microphoneReady" to JsonPrimitive(request.microphoneReady),
                "networkClass" to JsonPrimitive(request.networkClass),
            )
        val payload =
            service
                .joinRandomQueue(body, "Bearer $accessToken", idempotencyKey, correlationId)
                .successfulBody()
                .jsonObject
        return JoinRandomQueueResponse(
            queueMembershipId = payload.getValue("queueMembershipId").jsonPrimitive.content,
            joinedAt = payload.getValue("joinedAt").jsonPrimitive.content,
            partition = payload.getValue("partition").jsonPrimitive.content,
            status = payload.getValue("status").jsonPrimitive.content,
        )
    }

    public suspend fun cancelQueue(
        accessToken: String,
        idempotencyKey: String,
        correlationId: String,
    ): CancelQueueResponse {
        val payload =
            service
                .cancelQueue("Bearer $accessToken", idempotencyKey, correlationId)
                .successfulBody()
                .jsonObject
        return CancelQueueResponse(
            cancelled = payload.getValue("cancelled").jsonPrimitive.boolean,
            cooldownUntil = payload["cooldownUntil"]?.takeUnless { it is JsonNull }?.jsonPrimitive?.content,
        )
    }

    public suspend fun respondToMatch(
        matchId: String,
        decision: AcceptMatchDecision,
        expectedLeaseVersion: Long,
        accessToken: String,
        idempotencyKey: String,
        correlationId: String,
    ): AcceptMatchResponse {
        val body =
            jsonObjectBody(
                "decision" to JsonPrimitive(decision.name),
                "expectedLeaseVersion" to JsonPrimitive(expectedLeaseVersion),
            )
        val payload =
            service
                .respondToMatch(matchId, body, "Bearer $accessToken", idempotencyKey, correlationId)
                .successfulBody()
                .jsonObject
        return AcceptMatchResponse(
            matchId = payload.getValue("matchId").jsonPrimitive.content,
            state = AcceptMatchState.valueOf(payload.getValue("state").jsonPrimitive.content),
            leaseExpiresAt = payload.getValue("leaseExpiresAt").jsonPrimitive.content,
            battleId = payload["battleId"]?.takeUnless { it is JsonNull }?.jsonPrimitive?.content,
        )
    }

    public suspend fun getBattleSnapshot(
        battleId: String,
        afterSequence: Long?,
        accessToken: String,
        correlationId: String,
    ): GetBattleSnapshotResponse {
        val payload =
            service
                .getBattleSnapshot(battleId, afterSequence, "Bearer $accessToken", correlationId)
                .successfulBody()
                .jsonObject
        val participant = payload.getValue("participant").jsonObject
        val opponent = payload.getValue("opponent").jsonObject
        return GetBattleSnapshotResponse(
            battleId = payload.getValue("battleId").jsonPrimitive.content,
            state = BattleSnapshotState.valueOf(payload.getValue("state").jsonPrimitive.content),
            sequence = payload.getValue("sequence").jsonPrimitive.long,
            deadline = payload["deadline"]?.takeUnless { it is JsonNull }?.jsonPrimitive?.content,
            participant =
                BattleParticipantState(
                    participantId = participant.getValue("participantId").jsonPrimitive.content,
                    ready = participant.getValue("ready").jsonPrimitive.boolean,
                    connected = participant.getValue("connected").jsonPrimitive.boolean,
                    submittedCurrentAction = participant.getValue("submittedCurrentAction").jsonPrimitive.boolean,
                ),
            opponent =
                SafeBattleOpponent(
                    participantId = opponent.getValue("participantId").jsonPrimitive.content,
                    alias = opponent.getValue("alias").jsonPrimitive.content,
                    avatarId = opponent.getValue("avatarId").jsonPrimitive.content,
                    ready = opponent.getValue("ready").jsonPrimitive.boolean,
                    connected = opponent.getValue("connected").jsonPrimitive.boolean,
                ),
        )
    }

    public suspend fun getMediaGrant(
        battleId: String,
        request: GetMediaGrantRequest,
        accessToken: String,
        idempotencyKey: String,
        correlationId: String,
    ): GetMediaGrantResponse {
        val body =
            jsonObjectBody(
                "participantSessionId" to JsonPrimitive(request.participantSessionId),
                "clientProtocolVersion" to JsonPrimitive(request.clientProtocolVersion),
                "e2eePublicKey" to JsonPrimitive(request.e2eePublicKey),
            )
        val payload =
            service
                .getMediaGrant(battleId, body, "Bearer $accessToken", idempotencyKey, correlationId)
                .successfulBody()
                .jsonObject
        return GetMediaGrantResponse(
            serverUrl = payload.getValue("serverUrl").jsonPrimitive.content,
            roomName = payload.getValue("roomName").jsonPrimitive.content,
            participantToken = payload.getValue("participantToken").jsonPrimitive.content,
            expiresAt = payload.getValue("expiresAt").jsonPrimitive.content,
            e2eeEnvelope = payload.getValue("e2eeEnvelope").jsonPrimitive.content,
            iceServers =
                payload.getValue("iceServers").jsonArray.map { element ->
                    val server = element.jsonObject
                    MediaIceServer(
                        urls = server.getValue("urls").jsonArray.map { it.jsonPrimitive.content },
                        username = server["username"]?.takeUnless { it is JsonNull }?.jsonPrimitive?.content,
                        credential = server["credential"]?.takeUnless { it is JsonNull }?.jsonPrimitive?.content,
                    )
                },
        )
    }

    public companion object {
        public fun create(
            baseUrl: String,
            allowLocalCleartext: Boolean = false,
            client: OkHttpClient = MinduelHttpClientFactory.create(baseUrl, allowLocalCleartext),
        ): MinduelOnboardingBackend {
            val normalized = baseUrl.trim().let { if (it.endsWith('/')) it else "$it/" }
            val uri = URI(normalized)
            val local = uri.host in setOf("10.0.2.2", "localhost", "127.0.0.1")
            require(uri.host != null && (uri.scheme == "https" || allowLocalCleartext && uri.scheme == "http" && local)) {
                "API endpoint must use HTTPS; debug cleartext is limited to the local emulator host"
            }
            val service =
                Retrofit
                    .Builder()
                    .baseUrl(normalized)
                    .client(client)
                    .build()
                    .create(OnboardingWireService::class.java)
            return MinduelOnboardingBackend(service)
        }
    }
}

public data class ActivePolicy(
    val type: String,
    val version: String,
    val title: String,
    val body: String,
    val mandatory: Boolean,
    val publishedAt: String,
    val hash: String,
)

public data class PublicIdentityResult(
    val alias: String,
    val avatarId: String,
    val version: Long,
)

@Suppress("TooManyFunctions") // Retrofit contract mirrors the cohesive public transport façade above.
private interface OnboardingWireService {
    @POST("v1/profile/avatars")
    suspend fun uploadProfileAvatar(@Body body: RequestBody, @Header("Authorization") authorization: String): Response<ResponseBody>

    @GET("v1/profile/avatars/{id}/image")
    suspend fun profileAvatarImage(@Path("id") id: String, @Header("Authorization") authorization: String): Response<okhttp3.ResponseBody>

    @POST("v1/auth/email-code")
    suspend fun requestEmailCode(
        @Body request: RequestBody,
    ): Response<ResponseBody>

    @POST("v1/auth/{action}")
    suspend fun authenticateEmail(
        @Path(value = "action", encoded = true) action: String,
        @Body request: RequestBody,
    ): Response<ResponseBody>

    @GET("v1/policies")
    suspend fun listPolicies(
        @Query("language") language: String,
        @Header("X-Correlation-Id") correlationId: String,
    ): Response<ResponseBody>

    @POST("v1/auth/magic-link")
    suspend fun requestMagicLink(
        @Body body: RequestBody,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Header("X-Correlation-Id") correlationId: String,
    ): Response<ResponseBody>

    @GET("v1/auth/local/magic-link-token")
    suspend fun takeLocalMagicLinkToken(
        @Query("email") email: String,
        @Query("redirectNonce") redirectNonce: String,
        @Header("X-Correlation-Id") correlationId: String,
    ): Response<ResponseBody>

    @POST("v1/auth/magic-link/redeem")
    suspend fun redeemMagicLink(
        @Body body: RequestBody,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Header("X-Correlation-Id") correlationId: String,
    ): Response<ResponseBody>

    @POST("v1/auth/provider")
    suspend fun providerLogin(
        @Body body: RequestBody,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Header("X-Correlation-Id") correlationId: String,
    ): Response<ResponseBody>

    @POST("v1/consents")
    suspend fun recordConsent(
        @Body body: RequestBody,
        @Header("Authorization") authorization: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Header("X-Correlation-Id") correlationId: String,
    ): Response<ResponseBody>

    @POST("v1/eligibility/adult")
    suspend fun recordAdultEligibility(
        @Body body: RequestBody,
        @Header("Authorization") authorization: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Header("X-Correlation-Id") correlationId: String,
    ): Response<ResponseBody>

    @PATCH("v1/profile")
    suspend fun patchProfile(
        @Body body: RequestBody,
        @Header("Authorization") authorization: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Header("X-Correlation-Id") correlationId: String,
    ): Response<ResponseBody>

    @GET("v1/profile/alias-availability")
    suspend fun aliasAvailability(
        @Query("alias") alias: String,
        @Header("Authorization") authorization: String,
        @Header("X-Correlation-Id") correlationId: String,
    ): Response<ResponseBody>

    @GET("v1/assessment/current")
    suspend fun getAssessment(
        @Query("language") language: String,
        @Header("Authorization") authorization: String,
        @Header("X-Correlation-Id") correlationId: String,
    ): Response<ResponseBody>

    @PUT("v1/assessment/responses/{itemId}")
    suspend fun saveAssessmentResponse(
        @Path("itemId") itemId: String,
        @Body body: RequestBody,
        @Header("Authorization") authorization: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Header("X-Correlation-Id") correlationId: String,
    ): Response<ResponseBody>

    @POST("v1/assessment/complete")
    suspend fun completeAssessment(
        @Body body: RequestBody,
        @Header("Authorization") authorization: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Header("X-Correlation-Id") correlationId: String,
    ): Response<ResponseBody>

    @GET("v1/affinity/summary")
    suspend fun getAffinitySummary(
        @Query("language") language: String,
        @Header("Authorization") authorization: String,
        @Header("X-Correlation-Id") correlationId: String,
    ): Response<ResponseBody>

    @GET("v1/competitions")
    suspend fun listCompetitions(
        @Query("language") language: String,
        @Query("limit") limit: Int,
        @Query("search") search: String?,
        @Header("Authorization") authorization: String,
        @Header("X-Correlation-Id") correlationId: String,
    ): Response<ResponseBody>

    @GET("v1/competitions/{competitionVersionId}")
    suspend fun getCompetition(
        @Path("competitionVersionId") competitionVersionId: String,
        @Query("language") language: String,
        @Header("Authorization") authorization: String,
        @Header("X-Correlation-Id") correlationId: String,
    ): Response<ResponseBody>

    @POST("v1/queues/competition")
    suspend fun joinCompetitionQueue(
        @Body body: RequestBody,
        @Header("Authorization") authorization: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Header("X-Correlation-Id") correlationId: String,
    ): Response<ResponseBody>

    @POST("v1/queues/random")
    suspend fun joinRandomQueue(
        @Body body: RequestBody,
        @Header("Authorization") authorization: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Header("X-Correlation-Id") correlationId: String,
    ): Response<ResponseBody>

    @DELETE("v1/queues/current")
    suspend fun cancelQueue(
        @Header("Authorization") authorization: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Header("X-Correlation-Id") correlationId: String,
    ): Response<ResponseBody>

    @POST("v1/matches/{matchId}/accept")
    suspend fun respondToMatch(
        @Path("matchId") matchId: String,
        @Body body: RequestBody,
        @Header("Authorization") authorization: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Header("X-Correlation-Id") correlationId: String,
    ): Response<ResponseBody>

    @GET("v1/battles/{battleId}/snapshot")
    suspend fun getBattleSnapshot(
        @Path("battleId") battleId: String,
        @Query("afterSequence") afterSequence: Long?,
        @Header("Authorization") authorization: String,
        @Header("X-Correlation-Id") correlationId: String,
    ): Response<ResponseBody>

    @POST("v1/battles/{battleId}/media-grant")
    suspend fun getMediaGrant(
        @Path("battleId") battleId: String,
        @Body body: RequestBody,
        @Header("Authorization") authorization: String,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Header("X-Correlation-Id") correlationId: String,
    ): Response<ResponseBody>
}

private val JsonMediaType = "application/json; charset=utf-8".toMediaType()

private fun jsonBody(vararg values: Pair<String, String>): RequestBody =
    JsonObject(
        values.associate { (key, value) -> key to JsonPrimitive(value) },
    ).toString().toRequestBody(JsonMediaType)

private fun jsonObjectBody(vararg values: Pair<String, kotlinx.serialization.json.JsonElement>): RequestBody =
    JsonObject(values.toMap()).toString().toRequestBody(JsonMediaType)

private fun parseAssessmentProgress(payload: JsonObject): AssessmentProgress =
    AssessmentProgress(
        answeredItems = payload.getValue("answeredItems").jsonPrimitive.int,
        nextOrder = payload["nextOrder"]?.takeUnless { it is JsonNull }?.jsonPrimitive?.int,
        complete = payload.getValue("complete").jsonPrimitive.boolean,
        serverRevision = payload["serverRevision"]?.jsonPrimitive?.long ?: payload.getValue("answeredItems").jsonPrimitive.int.toLong(),
        batchStartOrder = payload["batchStartOrder"]?.jsonPrimitive?.int ?: 1,
        batchEndOrder = payload["batchEndOrder"]?.jsonPrimitive?.int ?: 8,
        gameReady = payload["gameReady"]?.jsonPrimitive?.boolean ?: false,
    )

private fun Response<ResponseBody>.successfulBody(): kotlinx.serialization.json.JsonElement {
    if (!isSuccessful) throw IOException("Minduel API request failed with HTTP ${code()}")
    val text = body()?.string() ?: throw IOException("Minduel API response was empty")
    return Json.parseToJsonElement(text)
}

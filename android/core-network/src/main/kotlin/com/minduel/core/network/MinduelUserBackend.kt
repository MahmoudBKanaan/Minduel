package com.minduel.core.network

import com.minduel.api.generated.BlockContextType
import com.minduel.api.generated.CreateAppealRequest
import com.minduel.api.generated.CreateAppealResponse
import com.minduel.api.generated.CreateBlockRequest
import com.minduel.api.generated.CreateBlockResponse
import com.minduel.api.generated.CreateReportRequest
import com.minduel.api.generated.CreateReportResponse
import com.minduel.api.generated.DeletionStatus
import com.minduel.api.generated.ExportStatus
import com.minduel.api.generated.GetDeletionStatusResponse
import com.minduel.api.generated.GetExportStatusResponse
import com.minduel.api.generated.GetHistoryResponse
import com.minduel.api.generated.GetProfileResponse
import com.minduel.api.generated.HistoryBattle
import com.minduel.api.generated.HistoryCompetition
import com.minduel.api.generated.HistoryOutcome
import com.minduel.api.generated.PatchProfileRequest
import com.minduel.api.generated.ProfileContentBoundary
import com.minduel.api.generated.ProfileLanguage
import com.minduel.api.generated.ProfileMatchingSettings
import com.minduel.api.generated.ProfileOptionalFields
import com.minduel.api.generated.ProfileVisibilitySettings
import com.minduel.api.generated.ReportContextType
import com.minduel.api.generated.RequestDeletionRequest
import com.minduel.api.generated.RequestDeletionResponse
import com.minduel.api.generated.RequestExportRequest
import com.minduel.api.generated.RequestExportResponse
import java.io.IOException
import java.net.URI
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Query

/** Authenticated transport for the post-onboarding participant screens. */
public class MinduelUserBackend private constructor(private val service: UserWireService) {
    public suspend fun getProfile(accessToken: String, correlationId: String): GetProfileResponse =
        parseProfile(service.getProfile(bearer(accessToken), correlationId).bodyOrThrow().jsonObject)

    public suspend fun patchProfile(
        request: PatchProfileRequest,
        accessToken: String,
        idempotencyKey: String,
        correlationId: String,
    ): GetProfileResponse {
        val fields = profilePatchFields(request)
        return parseProfile(service.patchProfile(JsonObject(fields).requestBody(), bearer(accessToken), idempotencyKey, correlationId).bodyOrThrow().jsonObject)
    }

    public suspend fun getHistory(language: String, cursor: String?, accessToken: String, correlationId: String): GetHistoryResponse {
        val payload = service.getHistory(language, cursor, 20, bearer(accessToken), correlationId).bodyOrThrow().jsonObject
        return GetHistoryResponse(
            items = payload.getValue("items").jsonArray.map { element ->
                val item = element.jsonObject
                val competition = item.getValue("competition").jsonObject
                HistoryBattle(
                    item.text("battleId"),
                    HistoryCompetition(competition.text("competitionVersionId"), competition.text("title")),
                    item.text("date"),
                    HistoryOutcome.valueOf(item.text("outcome")),
                    item.getValue("rawOwnScore").jsonPrimitive.double,
                    item.getValue("adjustedOwnScore").jsonPrimitive.double,
                    item.nullableText("opponentAlias"),
                )
            },
            nextCursor = payload.nullableText("nextCursor"),
        )
    }

    public suspend fun requestExport(request: RequestExportRequest, accessToken: String, idempotencyKey: String, correlationId: String): RequestExportResponse {
        val payload = service.requestExport(jsonBody("format" to request.format, "recentAuthenticationToken" to request.recentAuthenticationToken), bearer(accessToken), idempotencyKey, correlationId).bodyOrThrow().jsonObject
        return RequestExportResponse(payload.text("requestId"), payload.text("status"), payload.text("requestedAt"))
    }

    public suspend fun getExportStatus(requestId: String?, accessToken: String, correlationId: String): GetExportStatusResponse {
        val payload = service.getExportStatus(requestId, bearer(accessToken), correlationId).bodyOrThrow().jsonObject
        return GetExportStatusResponse(payload.text("requestId"), ExportStatus.valueOf(payload.text("status")), payload.text("requestedAt"), payload.nullableText("expiresAt"), payload.nullableText("downloadUrl"))
    }

    public suspend fun requestDeletion(request: RequestDeletionRequest, accessToken: String, idempotencyKey: String, correlationId: String): RequestDeletionResponse {
        val body = JsonObject(buildMap {
            request.reason?.let { put("reason", JsonPrimitive(it)) }
            put("recentAuthenticationToken", JsonPrimitive(request.recentAuthenticationToken))
            put("confirmationText", JsonPrimitive(request.confirmationText))
        }).requestBody()
        val payload = service.requestDeletion(body, bearer(accessToken), idempotencyKey, correlationId).bodyOrThrow().jsonObject
        return RequestDeletionResponse(payload.text("requestId"), payload.text("status"), payload.text("effectiveRestrictionAt"), payload.text("recoveryWindowEndsAt"))
    }

    public suspend fun getDeletionStatus(accessToken: String, correlationId: String): GetDeletionStatusResponse {
        val payload = service.getDeletionStatus(bearer(accessToken), correlationId).bodyOrThrow().jsonObject
        return GetDeletionStatusResponse(payload.nullableText("requestId"), DeletionStatus.valueOf(payload.text("status")), payload.getValue("retainedScopeSummary").jsonArray.map { it.jsonPrimitive.content }, payload.nullableText("completedAt"))
    }

    public suspend fun createReport(request: CreateReportRequest, accessToken: String, idempotencyKey: String, correlationId: String): CreateReportResponse {
        val body = JsonObject(buildMap {
            put("reasonCode", JsonPrimitive(request.reasonCode)); put("contextType", JsonPrimitive(request.contextType.name))
            request.battleId?.let { put("battleId", JsonPrimitive(it)) }
            put("targetParticipantId", JsonPrimitive(request.targetParticipantId)); put("note", JsonPrimitive(request.note)); put("blockAlso", JsonPrimitive(request.blockAlso))
        }).requestBody()
        val payload = service.createReport(body, bearer(accessToken), idempotencyKey, correlationId).bodyOrThrow().jsonObject
        return CreateReportResponse(payload.text("reportId"), payload.text("status"), payload.text("submittedAt"), payload.nullableText("blockId"))
    }

    public suspend fun createBlock(request: CreateBlockRequest, accessToken: String, idempotencyKey: String, correlationId: String): CreateBlockResponse {
        val payload = service.createBlock(jsonBody("targetParticipantId" to request.targetParticipantId, "contextType" to request.contextType.name, "contextId" to request.contextId), bearer(accessToken), idempotencyKey, correlationId).bodyOrThrow().jsonObject
        return CreateBlockResponse(payload.text("blockId"), payload.text("createdAt"), payload.getValue("active").jsonPrimitive.boolean)
    }

    public suspend fun createAppeal(request: CreateAppealRequest, accessToken: String, idempotencyKey: String, correlationId: String): CreateAppealResponse {
        val payload = service.createAppeal(jsonBody("moderationActionId" to request.moderationActionId, "statement" to request.statement), bearer(accessToken), idempotencyKey, correlationId).bodyOrThrow().jsonObject
        return CreateAppealResponse(payload.text("appealId"), payload.text("status"), payload.text("submittedAt"))
    }

    public companion object {
        public fun create(baseUrl: String, allowLocalCleartext: Boolean = false): MinduelUserBackend {
            val normalized = baseUrl.trim().let { if (it.endsWith('/')) it else "$it/" }
            val uri = URI(normalized)
            val local = uri.host in setOf("10.0.2.2", "localhost", "127.0.0.1")
            require(uri.host != null && (uri.scheme == "https" || allowLocalCleartext && uri.scheme == "http" && local))
            return MinduelUserBackend(Retrofit.Builder().baseUrl(normalized).build().create(UserWireService::class.java))
        }
    }
}

private interface UserWireService {
    @GET("v1/profile") suspend fun getProfile(@Header("Authorization") authorization: String, @Header("X-Correlation-Id") correlationId: String): Response<ResponseBody>
    @PATCH("v1/profile") suspend fun patchProfile(@Body body: RequestBody, @Header("Authorization") authorization: String, @Header("Idempotency-Key") idempotencyKey: String, @Header("X-Correlation-Id") correlationId: String): Response<ResponseBody>
    @GET("v1/history") suspend fun getHistory(@Query("language") language: String, @Query("cursor") cursor: String?, @Query("limit") limit: Int, @Header("Authorization") authorization: String, @Header("X-Correlation-Id") correlationId: String): Response<ResponseBody>
    @POST("v1/privacy/export") suspend fun requestExport(@Body body: RequestBody, @Header("Authorization") authorization: String, @Header("Idempotency-Key") idempotencyKey: String, @Header("X-Correlation-Id") correlationId: String): Response<ResponseBody>
    @GET("v1/privacy/export") suspend fun getExportStatus(@Query("requestId") requestId: String?, @Header("Authorization") authorization: String, @Header("X-Correlation-Id") correlationId: String): Response<ResponseBody>
    @POST("v1/privacy/deletion") suspend fun requestDeletion(@Body body: RequestBody, @Header("Authorization") authorization: String, @Header("Idempotency-Key") idempotencyKey: String, @Header("X-Correlation-Id") correlationId: String): Response<ResponseBody>
    @GET("v1/privacy/deletion") suspend fun getDeletionStatus(@Header("Authorization") authorization: String, @Header("X-Correlation-Id") correlationId: String): Response<ResponseBody>
    @POST("v1/reports") suspend fun createReport(@Body body: RequestBody, @Header("Authorization") authorization: String, @Header("Idempotency-Key") idempotencyKey: String, @Header("X-Correlation-Id") correlationId: String): Response<ResponseBody>
    @POST("v1/blocks") suspend fun createBlock(@Body body: RequestBody, @Header("Authorization") authorization: String, @Header("Idempotency-Key") idempotencyKey: String, @Header("X-Correlation-Id") correlationId: String): Response<ResponseBody>
    @POST("v1/appeals") suspend fun createAppeal(@Body body: RequestBody, @Header("Authorization") authorization: String, @Header("Idempotency-Key") idempotencyKey: String, @Header("X-Correlation-Id") correlationId: String): Response<ResponseBody>
}

private fun profilePatchFields(request: PatchProfileRequest): Map<String, JsonElement> = buildMap {
    request.alias?.let { put("alias", JsonPrimitive(it)) }
    request.avatarId?.let { put("avatarId", JsonPrimitive(it)) }
    request.bio?.let { put("bio", JsonPrimitive(it)) }
    request.countryBand?.let { put("countryBand", JsonPrimitive(it)) }
    request.educationBand?.let { put("educationBand", JsonPrimitive(it)) }
    request.interests?.let { put("interests", JsonArray(it.map(::JsonPrimitive))) }
    request.visibility?.let { put("visibility", visibilityPatch(it)) }
    request.matchingUse?.let { put("matchingUse", matchingUsePatch(it)) }
    request.contentBoundaries?.let { boundaries ->
        put("contentBoundaries", JsonArray(boundaries.map { JsonPrimitive(it.name) }))
    }
}

private fun visibilityPatch(patch: com.minduel.api.generated.ProfileVisibilityPatch): JsonObject = JsonObject(buildMap {
    patch.countryBand?.let { put("countryBand", JsonPrimitive(it)) }
    patch.educationBand?.let { put("educationBand", JsonPrimitive(it)) }
    patch.interests?.let { put("interests", JsonPrimitive(it)) }
    patch.bio?.let { put("bio", JsonPrimitive(it)) }
})

private fun matchingUsePatch(patch: com.minduel.api.generated.ProfileMatchingUsePatch): JsonObject = JsonObject(buildMap {
    patch.affinityVector?.let { put("affinityVector", JsonPrimitive(it)) }
    patch.interests?.let { put("interests", JsonPrimitive(it)) }
})

private fun parseProfile(payload: JsonObject): GetProfileResponse {
    val optional = payload.getValue("optionalFields").jsonObject
    val visibility = payload.getValue("visibilitySettings").jsonObject
    val matching = payload.getValue("matchingSettings").jsonObject
    return GetProfileResponse(
        payload.text("alias"), payload.text("avatarId"),
        ProfileOptionalFields(optional.nullableText("countryBand"), optional.nullableText("education"), optional.getValue("interests").jsonArray.map { it.jsonPrimitive.content }, optional.nullableText("selfDescription")),
        ProfileVisibilitySettings(visibility.bool("countryBand"), visibility.bool("education"), visibility.bool("interests"), visibility.bool("selfDescription")),
        ProfileMatchingSettings(matching.bool("affinityVector"), matching.bool("interests")),
        ProfileLanguage.valueOf(payload.text("language")),
        payload.getValue("contentBoundaries").jsonArray.map { ProfileContentBoundary.valueOf(it.jsonPrimitive.content) },
    )
}
private val UserJsonMediaType = "application/json; charset=utf-8".toMediaType()
private fun JsonObject.requestBody(): RequestBody = toString().toRequestBody(UserJsonMediaType)
private fun jsonBody(vararg values: Pair<String, String>): RequestBody = JsonObject(values.associate { (key, value) -> key to JsonPrimitive(value) }).requestBody()
private fun bearer(token: String): String = "Bearer $token"
private fun JsonObject.text(name: String): String = getValue(name).jsonPrimitive.content
private fun JsonObject.bool(name: String): Boolean = getValue(name).jsonPrimitive.boolean
private fun JsonObject.nullableText(name: String): String? = get(name)?.takeUnless { it is JsonNull }?.jsonPrimitive?.content
private fun Response<ResponseBody>.bodyOrThrow(): JsonElement {
    if (!isSuccessful) throw IOException("Minduel API request failed with HTTP ${code()}")
    return Json.parseToJsonElement(body()?.string() ?: throw IOException("Minduel API response was empty"))
}

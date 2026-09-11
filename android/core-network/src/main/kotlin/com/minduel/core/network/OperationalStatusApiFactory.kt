package com.minduel.core.network

import com.minduel.api.generated.GetOperationalStatusApi
import com.minduel.api.generated.GetOperationalStatusResponse
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query
import java.io.IOException
import java.net.URI

public object OperationalStatusApiFactory {
    public fun create(
        baseUrl: String,
        allowLocalCleartext: Boolean = false,
        client: OkHttpClient = MinduelHttpClientFactory.create(baseUrl, allowLocalCleartext),
    ): GetOperationalStatusApi {
        val normalized = baseUrl.trim().let { if (it.endsWith('/')) it else "$it/" }
        val uri = URI(normalized)
        val secure = uri.scheme == "https"
        val approvedLocalHost = uri.host == "10.0.2.2" || uri.host == "localhost" || uri.host == "127.0.0.1"
        require(uri.host != null && (secure || allowLocalCleartext && uri.scheme == "http" && approvedLocalHost)) {
            "API endpoint must use HTTPS; debug cleartext is limited to the local emulator host"
        }
        val service =
            Retrofit
                .Builder()
                .baseUrl(normalized)
                .client(client)
                .build()
                .create(StatusWireService::class.java)
        return RetrofitOperationalStatusApi(service)
    }
}

private interface StatusWireService {
    @GET("v1/status")
    suspend fun getStatus(
        @Query("clientProtocolVersion") clientProtocolVersion: String,
        @Header("X-Correlation-Id") correlationId: String?,
    ): Response<ResponseBody>
}

private class RetrofitOperationalStatusApi(
    private val service: StatusWireService,
) : GetOperationalStatusApi {
    override suspend fun getOperationalStatus(
        clientProtocolVersion: String,
        correlationId: String?,
    ): GetOperationalStatusResponse {
        require(clientProtocolVersion.isNotBlank() && clientProtocolVersion.length <= 64)
        val response = service.getStatus(clientProtocolVersion, correlationId)
        val body = response.successfulBodyText()
        val payload = Json.parseToJsonElement(body).jsonObject
        return GetOperationalStatusResponse(
            maintenanceMode = payload.getValue("maintenanceMode").jsonPrimitive.boolean,
            degradedFeatures = payload.getValue("degradedFeatures").jsonArray.map { it.jsonPrimitive.content },
            minimumProtocolVersion = payload.getValue("minimumProtocolVersion").jsonPrimitive.content,
            serverTime = payload.getValue("serverTime").jsonPrimitive.content,
            messageKey =
                payload
                    .getValue("messageKey")
                    .jsonPrimitive.contentOrNull
                    .requiredMessageKey(),
        )
    }
}

private fun Response<ResponseBody>.successfulBodyText(): String {
    if (!isSuccessful) {
        throw IOException("Operational status request failed with HTTP ${code()}")
    }
    return body()?.string() ?: throw IOException("Operational status response was empty")
}

private fun String?.requiredMessageKey(): String = this ?: throw IOException("Operational status message key was absent")

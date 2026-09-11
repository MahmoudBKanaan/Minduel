package com.minduel.core.network

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Authenticator
import okhttp3.Dns
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route
import okhttp3.logging.HttpLoggingInterceptor
import java.io.IOException
import java.net.InetAddress
import java.net.URI
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Process-safe view of credentials. Implementations must never persist the access token. */
public interface NetworkSessionStore {
    public fun accessToken(): String?

    public fun refreshCredential(): RefreshCredential?

    public fun replaceSession(session: RefreshedSession)

    public fun clearSession()
}

public data class RefreshCredential(
    val refreshToken: String,
    val sessionId: String,
    val deviceId: String,
)

public data class RefreshedSession(
    val accessToken: String,
    val refreshToken: String,
    val sessionId: String,
)

@Serializable
public data class ProblemDetail(
    val type: String? = null,
    val title: String? = null,
    val status: Int,
    val detail: String? = null,
    val code: String? = null,
    val correlationId: String? = null,
)

public class MinduelProblemException(
    public val problem: ProblemDetail,
) : IOException(problem.code ?: problem.title ?: "Minduel API request failed with HTTP ${problem.status}")

public object MinduelHttpClientFactory {
    private val json =
        Json {
            ignoreUnknownKeys = false
            isLenient = false
            explicitNulls = false
        }

    public fun create(
        baseUrl: String,
        allowLocalCleartext: Boolean,
        sessionStore: NetworkSessionStore? = null,
        networkLoggingEnabled: Boolean = false,
        apiDnsOverride: String? = null,
    ): OkHttpClient {
        val normalizedBaseUrl = validateBaseUrl(baseUrl, allowLocalCleartext)
        val baseClient =
            configuredBuilder()
                .addInterceptor(CorrelationAndAuthorizationInterceptor(sessionStore))
                .addInterceptor(ProblemDetailInterceptor(json))
                .addInterceptor(IdempotentRetryInterceptor())
        apiDnsOverride?.trim()?.takeIf(String::isNotEmpty)?.let { override ->
            val apiHost = requireNotNull(URI(normalizedBaseUrl).host)
            val address = InetAddress.getByName(override)
            require(address.isLoopbackAddress && apiHost.endsWith(".minduel.local")) {
                "A local API DNS override is limited to loopback for a Minduel local hostname"
            }
            baseClient.dns(SingleHostDns(apiHost, address))
        }
        if (networkLoggingEnabled) {
            baseClient.addInterceptor(
                // BASIC logs request/status lines only; it never emits authorization headers or bodies.
                HttpLoggingInterceptor().setLevel(HttpLoggingInterceptor.Level.BASIC),
            )
        }
        if (sessionStore != null) {
            baseClient.authenticator(SerializedRefreshAuthenticator(normalizedBaseUrl, sessionStore, json))
        }
        return baseClient.build()
    }

    private fun configuredBuilder(): OkHttpClient.Builder =
        OkHttpClient
            .Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .callTimeout(35, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)

    private fun validateBaseUrl(
        baseUrl: String,
        allowLocalCleartext: Boolean,
    ): String {
        val normalized = baseUrl.trim().let { if (it.endsWith('/')) it else "$it/" }
        val uri = URI(normalized)
        val local = uri.host in setOf("10.0.2.2", "localhost", "127.0.0.1")
        require(uri.userInfo == null && uri.host != null)
        require(uri.scheme == "https" || allowLocalCleartext && uri.scheme == "http" && local) {
            "API endpoint must use HTTPS; cleartext is limited to an explicit emulator-only profile"
        }
        return normalized
    }
}

/** Resolves only the local API name through the USB reverse tunnel. */
internal class SingleHostDns(
    private val apiHost: String,
    private val address: InetAddress,
) : Dns {
    override fun lookup(hostname: String): List<InetAddress> =
        if (hostname.equals(apiHost, ignoreCase = true)) listOf(address) else Dns.SYSTEM.lookup(hostname)
}

private class CorrelationAndAuthorizationInterceptor(
    private val sessionStore: NetworkSessionStore?,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val request =
            original
                .newBuilder()
                .header("X-Correlation-Id", original.header("X-Correlation-Id") ?: UUID.randomUUID().toString())
                .apply {
                    if (!original.url.encodedPath.startsWith("/v1/auth/") || original.url.encodedPath == "/v1/auth/logout") {
                        sessionStore?.accessToken()?.takeIf(String::isNotBlank)?.let { header("Authorization", "Bearer $it") }
                    }
                }.build()
        return chain.proceed(request)
    }
}

private class IdempotentRetryInterceptor : Interceptor {
    @Suppress("ReturnCount") // Early returns preserve OkHttp response ownership and prevent leaked bodies.
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.method !in setOf("GET", "HEAD")) return chain.proceed(request)
        return try {
            val first = chain.proceed(request)
            if (first.code !in setOf(502, 503, 504)) return first
            first.close()
            chain.proceed(request)
        } catch (firstFailure: IOException) {
            try {
                chain.proceed(request)
            } catch (_: IOException) {
                throw firstFailure
            }
        }
    }
}

private class ProblemDetailInterceptor(
    private val json: Json,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (response.isSuccessful) return response
        val correlationId = response.header("X-Correlation-Id") ?: chain.request().header("X-Correlation-Id")
        val raw = response.body.string()
        val problem =
            runCatching { json.decodeFromString<ProblemDetail>(raw) }.getOrElse {
                ProblemDetail(status = response.code, title = "HTTP ${response.code}", correlationId = correlationId)
            }
        response.close()
        throw MinduelProblemException(problem.copy(status = response.code, correlationId = problem.correlationId ?: correlationId))
    }
}

internal class SerializedRefreshAuthenticator(
    private val baseUrl: String,
    private val sessionStore: NetworkSessionStore,
    private val json: Json,
    private val refreshOverride: ((RefreshCredential) -> RefreshAttempt)? = null,
) : Authenticator {
    private val refreshClient by lazy {
        OkHttpClient
            .Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }
    private val refreshLock = Any()

    @Suppress("ReturnCount") // Authenticator exits immediately for loops, races, and invalid refresh state.
    override fun authenticate(
        route: Route?,
        response: Response,
    ): Request? {
        if (response.request.url.encodedPath
                .startsWith("/v1/auth/") &&
            response.request.url.encodedPath != "/v1/auth/logout"
        ) {
            return null
        }
        if (responseCount(response) > 1) return null
        val failedToken = response.request.header("Authorization")?.removePrefix("Bearer ")
        synchronized(refreshLock) {
            sessionStore.accessToken()?.takeIf { it != failedToken }?.let { current ->
                return response.request
                    .newBuilder()
                    .header("Authorization", "Bearer $current")
                    .build()
            }
            val credential = sessionStore.refreshCredential() ?: return null
            val refreshed =
                when (val attempt = refreshOverride?.invoke(credential) ?: refresh(credential)) {
                    is RefreshAttempt.Succeeded -> attempt.session
                    RefreshAttempt.Rejected -> {
                        // Only a definitive credential rejection ends the local session. Network
                        // outages and server failures must remain recoverable on the next request.
                        sessionStore.clearSession()
                        return null
                    }
                    RefreshAttempt.Unavailable -> return null
                }
            sessionStore.replaceSession(refreshed)
            return response.request
                .newBuilder()
                .header("Authorization", "Bearer ${refreshed.accessToken}")
                .build()
        }
    }

    private fun refresh(credential: RefreshCredential): RefreshAttempt {
        val payload = """{"refreshToken":"${credential.refreshToken.jsonEscaped()}","deviceId":"${credential.deviceId.jsonEscaped()}"}"""
        val request =
            Request
                .Builder()
                .url("${baseUrl}v1/auth/refresh")
                .header("Content-Type", "application/json")
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .header("X-Correlation-Id", UUID.randomUUID().toString())
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
        return try {
            refreshClient.newCall(request).execute().use { response ->
                when {
                    response.isSuccessful ->
                        runCatching { json.decodeFromString<RefreshWireResponse>(response.body.string()).toDomain() }
                            .fold(
                                onSuccess = RefreshAttempt::Succeeded,
                                onFailure = { RefreshAttempt.Unavailable },
                            )
                    response.code in TERMINAL_REFRESH_STATUSES -> RefreshAttempt.Rejected
                    else -> RefreshAttempt.Unavailable
                }
            }
        } catch (_: IOException) {
            RefreshAttempt.Unavailable
        }
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var current = response.priorResponse
        while (current != null) {
            count += 1
            current = current.priorResponse
        }
        return count
    }

    private companion object {
        val TERMINAL_REFRESH_STATUSES: Set<Int> = setOf(400, 401, 403, 409)
    }
}

internal sealed interface RefreshAttempt {
    data class Succeeded(val session: RefreshedSession) : RefreshAttempt

    data object Rejected : RefreshAttempt

    data object Unavailable : RefreshAttempt
}

@Serializable
private data class RefreshWireResponse(
    val accessToken: String,
    val accessTokenExpiresAt: String,
    val refreshToken: String,
    val sessionId: String,
) {
    fun toDomain(): RefreshedSession = RefreshedSession(accessToken, refreshToken, sessionId)
}

private fun String.jsonEscaped(): String = replace("\\", "\\\\").replace("\"", "\\\"")

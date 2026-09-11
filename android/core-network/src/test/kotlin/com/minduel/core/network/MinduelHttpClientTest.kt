package com.minduel.core.network

import kotlinx.serialization.json.Json
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

class MinduelHttpClientTest {
    @Test
    fun `local API DNS override maps only the API hostname`() {
        val loopback = InetAddress.getByName("127.0.0.1")
        val dns = SingleHostDns("api.minduel.local", loopback)

        assertEquals(listOf(loopback), dns.lookup("api.minduel.local"))
        assertThrows(UnknownHostException::class.java) { dns.lookup("not-a-real-host.invalid") }
    }

    @Test
    fun `concurrent unauthorized responses share one refresh`() {
        val refreshCount = AtomicInteger()
        val store = TestSessionStore()
        val baseUrl = "http://127.0.0.1/"
        val authenticator =
            SerializedRefreshAuthenticator(baseUrl, store, Json) {
                refreshCount.incrementAndGet()
                Thread.sleep(30)
                RefreshAttempt.Succeeded(RefreshedSession("new-access", "new-refresh", "session-1"))
            }
        val workers = Executors.newFixedThreadPool(6)
        try {
            val results =
                workers
                    .invokeAll(
                        List(6) {
                            Callable {
                                val failedRequest =
                                    Request.Builder()
                                        .url("${baseUrl}resource")
                                        .header("Authorization", "Bearer expired-access")
                                        .build()
                                val unauthorized =
                                    Response.Builder()
                                        .request(failedRequest)
                                        .protocol(Protocol.HTTP_1_1)
                                        .code(401)
                                        .message("Unauthorized")
                                        .build()
                                authenticator.authenticate(null, unauthorized)?.header("Authorization")
                            }
                        },
                    ).map { it.get() }
            assertEquals(List(6) { "Bearer new-access" }, results)
            assertEquals(1, refreshCount.get())
            assertEquals("new-access", store.accessToken())
        } finally {
            workers.shutdownNow()
        }
    }

    @Test
    fun `transient refresh failure preserves recoverable session`() {
        val store = TestSessionStore()
        val authenticator = SerializedRefreshAuthenticator("http://127.0.0.1/", store, Json) { RefreshAttempt.Unavailable }

        assertNull(authenticator.authenticate(null, unauthorizedResponse()))
        assertEquals(0, store.clearCount)
        assertEquals("refresh-1", store.refreshCredential()?.refreshToken)
    }

    @Test
    fun `rejected refresh clears unusable session`() {
        val store = TestSessionStore()
        val authenticator = SerializedRefreshAuthenticator("http://127.0.0.1/", store, Json) { RefreshAttempt.Rejected }

        assertNull(authenticator.authenticate(null, unauthorizedResponse()))
        assertEquals(1, store.clearCount)
        assertNull(store.refreshCredential())
    }

    private fun unauthorizedResponse(): Response =
        Response.Builder()
            .request(
                Request.Builder()
                    .url("http://127.0.0.1/resource")
                    .header("Authorization", "Bearer expired-access")
                    .build(),
            )
            .protocol(Protocol.HTTP_1_1)
            .code(401)
            .message("Unauthorized")
            .build()
}

private class TestSessionStore : NetworkSessionStore {
    @Volatile private var accessToken: String? = "expired-access"

    @Volatile private var credential: RefreshCredential? = RefreshCredential("refresh-1", "session-1", "device-1")

    @Volatile var clearCount: Int = 0

    override fun accessToken(): String? = accessToken

    override fun refreshCredential(): RefreshCredential? = credential

    override fun replaceSession(session: RefreshedSession) {
        accessToken = session.accessToken
        credential = RefreshCredential(session.refreshToken, session.sessionId, requireNotNull(credential).deviceId)
    }

    override fun clearSession() {
        accessToken = null
        credential = null
        clearCount += 1
    }
}

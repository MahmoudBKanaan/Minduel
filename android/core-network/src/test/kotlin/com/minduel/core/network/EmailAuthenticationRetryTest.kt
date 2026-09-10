package com.minduel.core.network

import kotlinx.serialization.json.Json
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.junit.Assert.assertNull
import org.junit.Test

class EmailAuthenticationRetryTest {
    @Test fun wrongCredentialsNeverRefreshOrReplaySingleUseCodes() {
        val store =
            object : NetworkSessionStore {
                override fun accessToken(): String? = error("Must not read another account session")

                override fun refreshCredential(): RefreshCredential? = error("Must not refresh after incorrect credentials")

                override fun replaceSession(session: RefreshedSession) = error("Must not replace an existing session")

                override fun clearSession() = error("Must not clear an existing session")
            }
        val authenticator = SerializedRefreshAuthenticator("http://127.0.0.1/", store, Json)
        listOf("register", "email-code", "password/login", "password/reset").forEach { path ->
            val response =
                Response
                    .Builder()
                    .request(Request.Builder().url("http://127.0.0.1/v1/auth/$path").build())
                    .protocol(Protocol.HTTP_1_1)
                    .code(401)
                    .message("Unauthorized")
                    .build()
            assertNull(authenticator.authenticate(null, response))
        }
    }
}

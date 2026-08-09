package com.minduel.app.architecture

import com.minduel.api.generated.GetOperationalStatusApi
import com.minduel.api.generated.GetOperationalStatusResponse
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class StartupRepositoryUseCaseTest {
    @Test fun `repository and use case forward protocol and correlation identifiers`() = runBlocking {
        val calls = mutableListOf<Pair<String, String?>>()
        val remote = object : GetOperationalStatusApi {
            override suspend fun getOperationalStatus(clientProtocolVersion: String, correlationId: String?): GetOperationalStatusResponse {
                calls += clientProtocolVersion to correlationId
                return GetOperationalStatusResponse(false, emptyList(), "1", "2026-08-09T00:00:00Z", "ok")
            }
        }
        val useCase = StartupUseCases(OperationalStatusRepository(remote))

        val response = useCase.status("1", "correlation-1")

        assertEquals(false, response.maintenanceMode)
        assertEquals(listOf("1" to "correlation-1"), calls)
    }
}

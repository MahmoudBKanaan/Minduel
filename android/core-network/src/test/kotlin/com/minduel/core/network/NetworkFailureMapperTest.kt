package com.minduel.core.network

import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Test

class NetworkFailureMapperTest {
    @Test fun `transport failure maps to offline`() {
        assertEquals(NetworkFailureKind.OFFLINE, NetworkFailureMapper.classify(UnknownHostException()))
    }

    @Test fun `problem codes map to stable presentation states`() {
        assertEquals(NetworkFailureKind.COOLDOWN, kind(429, "RATE_LIMITED"))
        assertEquals(NetworkFailureKind.MAINTENANCE, kind(503, "MAINTENANCE_MODE"))
        assertEquals(NetworkFailureKind.UNSUPPORTED_VERSION, kind(426, "CLIENT_VERSION_UNSUPPORTED"))
        assertEquals(NetworkFailureKind.DEPENDENCY_UNAVAILABLE, kind(503, "LIVEKIT_UNAVAILABLE"))
        assertEquals(NetworkFailureKind.VALIDATION, kind(422, "VALIDATION_FAILED"))
    }

    private fun kind(status: Int, code: String): NetworkFailureKind =
        NetworkFailureMapper.classify(MinduelProblemException(ProblemDetail(status = status, code = code)))
}

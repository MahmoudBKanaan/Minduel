package com.minduel.core.common
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
class OutcomeTest {
    @Test fun stableErrorCodeIsRetained() = assertEquals("NETWORK_TIMEOUT", ErrorCode("NETWORK_TIMEOUT").value)
    @Test fun displayTextCannotBeUsedAsErrorCode() {
        assertThrows(IllegalArgumentException::class.java) { ErrorCode("Network timeout") }
    }
}


package com.minduel.core.network
import org.junit.Assert.assertThrows
import org.junit.Test

class ApiEndpointTest {
    @Test fun invariantHolds() {
        assertThrows(IllegalArgumentException::class.java) { ApiEndpoint.parse("http://example.invalid") }
    }
}

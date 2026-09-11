package com.minduel.core.security
import org.junit.Assert.assertEquals
import org.junit.Test

class SensitiveValuePolicyTest {
    @Test fun invariantHolds() {
        assertEquals("<redacted>", SensitiveValuePolicy.redact("secret"))
    }
}

package com.minduel.feature.auth

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ExternalCredentialAdapterTest {
    @Test
    fun `local assertions are deterministic and profile gated`() {
        runBlocking {
            val nonce = "123e4567-e89b-12d3-a456-426614174000"
            val adapter = LocalDeterministicCredentialAdapter(enabled = true)
            assertEquals("minduel-local:passkey:$nonce", adapter.assertion(ExternalCredentialKind.PASSKEY, nonce))
            val disabled =
                runCatching {
                    LocalDeterministicCredentialAdapter(enabled = false).assertion(ExternalCredentialKind.GOOGLE, nonce)
                }
            check(disabled.isFailure)
        }
    }
}

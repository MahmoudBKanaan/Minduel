package com.minduel.feature.auth

import org.junit.Assert.assertEquals
import org.junit.Test

class EmailCodeAutofillTest {
    private val state = AuthenticationUiState(email = "person@example.test")

    private fun apply(
        current: AuthenticationUiState = state,
        enabled: Boolean = true,
        code: String? = "012345",
        challenge: String = "challenge-1",
    ) = current.withEmailCodeChallenge(
        "person@example.test", AuthenticationMode.STARTER, challenge, 60000L, code, enabled,
    )

    @Test fun localResponseFillsAllSixDigitsIncludingLeadingZero() {
        val result = apply()
        assertEquals("012345", result.verificationCode)
        assertEquals("challenge-1", result.challengeId)
        assertEquals(state.email, result.codeEmail)
    }

    @Test fun releaseAndMalformedResponsesCannotAutofill() {
        assertEquals("", apply(enabled = false).verificationCode)
        listOf(null, "12345", "1234567", "abcdef").forEach {
            assertEquals("", apply(code = it).verificationCode)
        }
    }

    @Test fun responseCannotFillAnotherEmailOrFlow() {
        val changedEmail = state.copy(email = "other@example.test")
        val changedMode = state.copy(mode = AuthenticationMode.RECOVERY)
        assertEquals(changedEmail, apply(changedEmail))
        assertEquals(changedMode, apply(changedMode))
    }

    @Test fun cooldownPreservesAnEnteredCodeButNewChallengeClearsIt() {
        val entered = state.copy(challengeId = "challenge-1", verificationCode = "345678")
        assertEquals("345678", apply(entered, code = null).verificationCode)
        assertEquals("", apply(entered, code = null, challenge = "challenge-2").verificationCode)
    }
}

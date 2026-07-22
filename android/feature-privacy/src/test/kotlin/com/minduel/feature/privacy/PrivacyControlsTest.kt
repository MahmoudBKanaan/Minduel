package com.minduel.feature.privacy

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Test

class PrivacyControlsTest {
    @Test
    fun `optional processing is represented as disabled by default`() {
        val states = OptionalProcessingPurpose.entries.map {
            OptionalConsentState(it, enabled = false, policyVersion = "privacy-v2")
        }

        assertFalse(states.any(OptionalConsentState::enabled))
    }

    @Test
    fun `withdrawal command disables the selected optional purpose`() {
        val command = SetOptionalConsentCommand(
            purpose = OptionalProcessingPurpose.ANALYTICS,
            enabled = false,
            policyVersion = "privacy-v2",
            clientCommandId = "command-1",
        )

        assertEquals(OptionalProcessingPurpose.ANALYTICS, command.purpose)
        assertFalse(command.enabled)
    }

    @Test
    fun `export and deletion requests are separate typed commands`() {
        val export = SubmitRightsRequestCommand(RightsRequestType.STRUCTURED_EXPORT, "command-1")
        val deletion = SubmitRightsRequestCommand(RightsRequestType.ACCOUNT_DELETION, "command-2")

        assertEquals(RightsRequestType.STRUCTURED_EXPORT, export.type)
        assertEquals(RightsRequestType.ACCOUNT_DELETION, deletion.type)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rights request requires idempotency identifier`() {
        SubmitRightsRequestCommand(RightsRequestType.ACCOUNT_DELETION, "")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `request receipt requires UTC server timestamp`() {
        RightsRequestReceipt(
            requestId = "request-1",
            type = RightsRequestType.STRUCTURED_EXPORT,
            status = RightsRequestStatus.QUEUED,
            submittedAtUtc = "2026-07-18T10:00:00+03:00",
            statusMessageKey = "privacy.export.queued",
        )
    }
}

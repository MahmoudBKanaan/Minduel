package com.minduel.feature.consent

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsentContinuationPolicyTest {
    private val accepted =
        ConsentSelection(
            adult = true,
            terms = true,
            privacyCommunity = true,
            profiling = true,
            matching = true,
        )

    @Test fun `microphone permission is mandatory after required policies are accepted`() {
        assertFalse(ConsentContinuationPolicy.canContinue(accepted, microphoneGranted = false, submitting = false))
        assertTrue(ConsentContinuationPolicy.canContinue(accepted, microphoneGranted = true, submitting = false))
    }

    @Test fun `permission cannot bypass policy acceptance or an active submission`() {
        assertFalse(ConsentContinuationPolicy.canContinue(ConsentSelection(), microphoneGranted = true, submitting = false))
        assertFalse(ConsentContinuationPolicy.canContinue(accepted, microphoneGranted = true, submitting = true))
    }
}

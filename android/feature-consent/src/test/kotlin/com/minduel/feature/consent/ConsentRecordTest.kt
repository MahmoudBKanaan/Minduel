package com.minduel.feature.consent

import java.time.Instant
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsentRecordTest {
    @Test
    fun invariantHolds() {
        assertTrue(ConsentRecord("privacy-v1", Instant.EPOCH, true).permitsLiveInteraction)
    }
}

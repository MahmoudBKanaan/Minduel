package com.minduel.feature.consent

import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ConsentRecordTest {
    @Test
    fun invariantHolds() {
        assertTrue(ConsentRecord("privacy-v1", Instant.EPOCH, true).permitsLiveInteraction)
    }
}

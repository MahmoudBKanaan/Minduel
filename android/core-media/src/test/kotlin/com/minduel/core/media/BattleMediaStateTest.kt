package com.minduel.core.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

public class BattleMediaStateTest {
    @Test
    public fun microphoneStartsUnpublishedAndMuted() {
        val state = BattleMediaState()
        assertFalse(state.microphonePublished)
        assertEquals(true, state.muted)
    }

    @Test
    public fun qualityReportContainsOnlyBoundedOperationalLabels() {
        val report =
            MediaQualityReport.from(
                packetLossRatio = 0.02,
                jitterMilliseconds = 44.0,
                rttMilliseconds = 230.0,
                candidateType = "relay",
            )
        assertEquals("1_5pct", report.packetLossBucket)
        assertEquals("30_50ms", report.jitterBucket)
        assertEquals("200_400ms", report.rttBucket)
        assertEquals("yes", report.turnUsage)
        val exposed = report::class.java.declaredFields.map { it.name.lowercase() }
        assertFalse(
            exposed.any { name ->
                name.contains("audio") ||
                    name.contains("token") ||
                    name.contains("participant") ||
                    name.contains("account") ||
                    name.contains("battle") ||
                    name == "id"
            },
        )
    }
}

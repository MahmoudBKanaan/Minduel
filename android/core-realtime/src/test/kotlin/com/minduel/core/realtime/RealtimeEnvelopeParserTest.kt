package com.minduel.core.realtime

import com.minduel.core.realtime.event.MatchFoundEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import kotlin.io.path.Path

class RealtimeEnvelopeParserTest {
    @Test
    fun parsesStrictMatchFoundEnvelope() {
        val raw = example("match-found.json")
        val parsed = RealtimeEnvelopeParser.parse(raw)
        assertEquals("MATCH_FOUND", parsed.type)
        assertTrue(parsed.event is MatchFoundEvent)
    }

    @Test
    fun rejectsUnknownEventType() {
        val raw = example("match-found.json").replace("MATCH_FOUND", "CLIENT_AUTHORITY")
        assertThrows(IllegalArgumentException::class.java) { RealtimeEnvelopeParser.parse(raw) }
    }

    private fun example(name: String): String {
        var directory = Path(requireNotNull(System.getProperty("user.dir"))).toAbsolutePath()
        repeat(8) {
            val candidate = directory.resolve("contracts/websocket/examples/$name")
            if (Files.exists(candidate)) return Files.readString(candidate)
            val parent = directory.parent ?: error("Repository root not found")
            directory = parent
        }
        error("Contract example not found")
    }
}

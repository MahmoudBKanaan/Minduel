package com.minduel.core.realtime.event

import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

public class MediaGrantReadyEventJsonTest {
    @Test public fun parsesSharedGoldenAndReducesImmutableMediaState(): Unit {
        val event = MediaGrantReadyEvent.fromJsonString(Files.readString(findFixture()))
        val original = ImmutableBattleMediaState()
        val reduced = MediaGrantReadyEventReducer.reduce(original, event)
        assertTrue(reduced.grantAvailable)
        assertEquals(3L, reduced.lastSequence)
        assertFalse(original.grantAvailable)
    }

    @Test public fun goldenExcludesTokensAndForbiddenRecipientFields(): Unit {
        val json = Files.readString(findFixture())
        listOf(
            "participantToken", "serverUrl", "roomName", "e2eeEnvelope",
            "vector", "strikeTotal", "privateIdentity", "reportNotes",
        ).forEach { assertFalse(json.contains("\"$it\"")) }
    }

    private fun findFixture(): Path {
        var directory = Path.of(System.getProperty("user.dir")).toAbsolutePath()
        repeat(6) {
            val candidate = directory.resolve("contracts/websocket/examples/media-grant-ready.json")
            if (Files.exists(candidate)) return candidate
            directory = directory.parent ?: directory
        }
        throw IllegalStateException("Shared media-grant-ready golden fixture not found")
    }
}

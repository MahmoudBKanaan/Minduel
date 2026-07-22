package com.minduel.core.realtime.event

import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

public class QueueJoinedEventJsonTest {
    @Test public fun parsesSharedGoldenAndReducesImmutableQueueState(): Unit {
        val json = Files.readString(findFixture())
        val event = QueueJoinedEvent.fromJsonString(json)
        val original = ImmutableQueueState()
        val reduced = QueueJoinedEventReducer.reduce(original, event)
        assertEquals(QueueMode.RANDOM, reduced.mode)
        assertEquals(QueueStatus.WAITING, reduced.status)
        assertEquals(-1L, original.lastSequence)
        assertEquals(0L, reduced.lastSequence)
    }

    @Test public fun goldenExcludesForbiddenRecipientFields(): Unit {
        val json = Files.readString(findFixture())
        listOf("vector", "strikeTotal", "privateIdentity", "reportNotes", "rawQueueSize")
            .forEach { assertFalse(json.contains("\"$it\"")) }
    }

    private fun findFixture(): Path {
        var directory = Path.of(System.getProperty("user.dir")).toAbsolutePath()
        repeat(6) {
            val candidate = directory.resolve("contracts/websocket/examples/queue-joined.json")
            if (Files.exists(candidate)) return candidate
            directory = directory.parent ?: directory
        }
        throw IllegalStateException("Shared queue-joined golden fixture not found")
    }
}

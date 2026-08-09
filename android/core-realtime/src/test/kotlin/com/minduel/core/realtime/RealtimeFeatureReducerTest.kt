package com.minduel.core.realtime

import com.minduel.core.realtime.event.QueueJoinedEvent
import com.minduel.core.realtime.event.QueueMode
import com.minduel.core.realtime.event.QueueStatus
import java.time.OffsetDateTime
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Test

class RealtimeFeatureReducerTest {
    @Test fun `queue event updates immutable projection and latest index`() {
        val battleId = UUID.randomUUID()
        val event = QueueJoinedEvent("1.0", UUID.randomUUID(), battleId, 1, OffsetDateTime.now(), UUID.randomUUID(), UUID.randomUUID(), QueueMode.RANDOM, "local", OffsetDateTime.now(), QueueStatus.WAITING)
        val envelope = RealtimeEnvelope("1.0", event.eventId, "QUEUE_JOINED", battleId, 1, event.serverTime, event.correlationId, event)

        val next = RealtimeFeatureReducer.reduce(RealtimeFeatureState(), envelope)

        assertEquals(event.queueMembershipId, next.matchmaking.queue.membershipId)
        assertEquals(1, next.matchmaking.queue.lastSequence)
        assertEquals(envelope, next.latestByType["QUEUE_JOINED"])
    }
}

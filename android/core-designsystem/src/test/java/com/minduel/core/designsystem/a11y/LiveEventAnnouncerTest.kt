package com.minduel.core.designsystem.a11y

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ticket 2343. */
class LiveEventAnnouncerTest {
    @Test
    fun announcesRequiredLiveEvents() {
        assertEquals("a11y_match_found", LiveEventAnnouncer.matchFound("Alex").stringKey)
        assertEquals("a11y_score_reveal", LiveEventAnnouncer.scoreReveal(8, 7).stringKey)
        assertEquals("a11y_reconnect_countdown", LiveEventAnnouncer.reconnectCountdown(9).stringKey)
        assertEquals("a11y_round_transition", LiveEventAnnouncer.roundTransition(3).stringKey)
        assertEquals(
            "a11y_battle_result",
            LiveEventAnnouncer.battleResult("result_win", 72, 65).stringKey,
        )
        assertEquals(5, LiveEventAnnouncer.allEventKeys().size)
    }

    @Test
    fun neverExposesHiddenStrikesInPayload() {
        val announcements =
            listOf(
                LiveEventAnnouncer.matchFound(),
                LiveEventAnnouncer.scoreReveal(10, 0),
                LiveEventAnnouncer.reconnectCountdown(0),
                LiveEventAnnouncer.roundTransition(10),
                LiveEventAnnouncer.battleResult("result_tie", 50, 50),
            )
        val banned = LiveEventAnnouncer.forbiddenPayloadTokens()
        announcements.forEach { a ->
            val blob = (listOf(a.stringKey) + a.args).joinToString(" ").lowercase()
            banned.forEach { token -> assertFalse(blob.contains(token)) }
        }
    }

    @Test
    fun rejectsStrikeSmugglingInResultLabel() {
        assertThrows(IllegalArgumentException::class.java) {
            LiveEventAnnouncer.battleResult("won_with_strikes", 80, 70)
        }
    }

    @Test
    fun stringResourcesExistForEventKeys() {
        // Structural: keys must be present in EN/AR resource parity test set
        assertTrue(LiveEventAnnouncer.allEventKeys().contains("a11y_match_found"))
    }
}

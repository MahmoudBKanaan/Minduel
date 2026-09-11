package com.minduel.core.designsystem.a11y

/**
 * Screen-reader announcements for high-priority live events (ticket 2343 / KB §34 / §14).
 *
 * Announces: match found, score reveal, reconnect countdown, round transition, result.
 * **Never** includes hidden strike counts, live strike fields, or pre-result strike totals.
 */
public object LiveEventAnnouncer {
    public enum class LiveEvent {
        MATCH_FOUND,
        SCORE_REVEAL,
        RECONNECT_COUNTDOWN,
        ROUND_TRANSITION,
        BATTLE_RESULT,
    }

    public data class LiveAnnouncement(
        val event: LiveEvent,
        val stringKey: String,
        val args: List<String> = emptyList(),
        val polite: Boolean = false,
    ) {
        init {
            require(stringKey.isNotBlank())
            // Hard guard: payload must never smuggle strike fields
            val banned = listOf("strike", "strikes", "hidden_strike", "live_strike")
            val haystack = (listOf(stringKey) + args).joinToString(" ").lowercase()
            require(banned.none { haystack.contains(it) }) {
                "Live announcements must not expose strike information"
            }
        }
    }

    public fun matchFound(opponentAlias: String? = null): LiveAnnouncement =
        LiveAnnouncement(
            event = LiveEvent.MATCH_FOUND,
            stringKey = "a11y_match_found",
            args = listOf(opponentAlias?.takeIf { it.isNotBlank() } ?: ""),
            polite = false,
        )

    /**
     * Both scores revealed together after mutual lock (KB score-reveal).
     * Does not mention strikes.
     */
    public fun scoreReveal(ownScore: Int, opponentScore: Int): LiveAnnouncement {
        require(ownScore in 0..10 && opponentScore in 0..10)
        return LiveAnnouncement(
            event = LiveEvent.SCORE_REVEAL,
            stringKey = "a11y_score_reveal",
            args = listOf(ownScore.toString(), opponentScore.toString()),
            polite = false,
        )
    }

    public fun reconnectCountdown(secondsRemaining: Int): LiveAnnouncement {
        require(secondsRemaining >= 0)
        return LiveAnnouncement(
            event = LiveEvent.RECONNECT_COUNTDOWN,
            stringKey = "a11y_reconnect_countdown",
            args = listOf(secondsRemaining.toString()),
            polite = true,
        )
    }

    public fun roundTransition(roundNumber: Int, totalRounds: Int = 10): LiveAnnouncement {
        require(roundNumber in 1..totalRounds)
        return LiveAnnouncement(
            event = LiveEvent.ROUND_TRANSITION,
            stringKey = "a11y_round_transition",
            args = listOf(roundNumber.toString(), totalRounds.toString()),
            polite = false,
        )
    }

    /**
     * Result announcement: outcome and adjusted scores only.
     * Strike totals may appear only on the result page UI; this announcement omits them
     * to avoid premature or ambient disclosure during transition (KB §14.4–14.7).
     */
    public fun battleResult(
        outcomeLabelKey: String,
        ownAdjusted: Int,
        opponentAdjusted: Int,
    ): LiveAnnouncement {
        require(ownAdjusted in 0..100 && opponentAdjusted in 0..100)
        require(outcomeLabelKey.isNotBlank())
        require(!outcomeLabelKey.lowercase().contains("strike"))
        return LiveAnnouncement(
            event = LiveEvent.BATTLE_RESULT,
            stringKey = "a11y_battle_result",
            args = listOf(outcomeLabelKey, ownAdjusted.toString(), opponentAdjusted.toString()),
            polite = false,
        )
    }

    public fun allEventKeys(): Set<String> =
        setOf(
            "a11y_match_found",
            "a11y_score_reveal",
            "a11y_reconnect_countdown",
            "a11y_round_transition",
            "a11y_battle_result",
        )

    /** Explicit denylist for regression tests. */
    public fun forbiddenPayloadTokens(): Set<String> =
        setOf(
            "strike",
            "strikes",
            "hidden_strike",
            "live_strike",
            "strike_count",
            "unfair_count",
        )
}

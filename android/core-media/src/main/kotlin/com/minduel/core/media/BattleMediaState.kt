package com.minduel.core.media

public enum class MediaConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    FAILED,
}

public enum class MediaAudioRoute {
    SPEAKER,
    EARPIECE,
    WIRED_HEADSET,
    BLUETOOTH,
    NONE,
}

/** UI-safe media state. It contains no room, participant, token, key, or audio-content values. */
public data class BattleMediaState(
    val connection: MediaConnectionState = MediaConnectionState.DISCONNECTED,
    val microphonePublished: Boolean = false,
    val muted: Boolean = true,
    val opponentAudioSubscribed: Boolean = false,
    val route: MediaAudioRoute = MediaAudioRoute.NONE,
    val availableRoutes: Set<MediaAudioRoute> = emptySet(),
    val interrupted: Boolean = false,
    val reconnectCount: Int = 0,
    val quality: MediaQualityBucket = MediaQualityBucket.UNKNOWN,
)

/** Deliberately coarse and bounded labels suitable for operational media telemetry. */
public enum class MediaQualityBucket {
    EXCELLENT,
    GOOD,
    POOR,
    LOST,
    UNKNOWN,
}

/** Privacy-safe report: every value comes from a closed, low-cardinality enum. */
public data class MediaQualityReport(
    val packetLossBucket: String,
    val jitterBucket: String,
    val rttBucket: String,
    val turnUsage: String,
) {
    init {
        require(packetLossBucket in PACKET_LOSS_BUCKETS)
        require(jitterBucket in JITTER_BUCKETS)
        require(rttBucket in RTT_BUCKETS)
        require(turnUsage in setOf("yes", "no", "unknown"))
    }

    public companion object {
        private val PACKET_LOSS_BUCKETS = setOf("0", "0_1pct", "1_5pct", "5_10pct", "10_25pct", "25pct_plus", "unknown")
        private val JITTER_BUCKETS = setOf("lt_10ms", "10_30ms", "30_50ms", "50_100ms", "ge_100ms", "unknown")
        private val RTT_BUCKETS = setOf("lt_50ms", "50_100ms", "100_200ms", "200_400ms", "ge_400ms", "unknown")

        public fun from(
            packetLossRatio: Double?,
            jitterMilliseconds: Double?,
            rttMilliseconds: Double?,
            candidateType: String?,
        ): MediaQualityReport =
            MediaQualityReport(
                packetLossBucket = packetLossBucket(packetLossRatio),
                jitterBucket = jitterBucket(jitterMilliseconds),
                rttBucket = rttBucket(rttMilliseconds),
                turnUsage = turnUsage(candidateType),
            )

        private fun packetLossBucket(value: Double?): String =
            when {
                value == null || value !in 0.0..1.0 -> "unknown"
                value == 0.0 -> "0"
                value <= 0.01 -> "0_1pct"
                value <= 0.05 -> "1_5pct"
                value <= 0.10 -> "5_10pct"
                value <= 0.25 -> "10_25pct"
                else -> "25pct_plus"
            }

        private fun jitterBucket(value: Double?): String =
            when {
                value == null || value < 0 -> "unknown"
                value < 10 -> "lt_10ms"
                value < 30 -> "10_30ms"
                value < 50 -> "30_50ms"
                value < 100 -> "50_100ms"
                else -> "ge_100ms"
            }

        private fun rttBucket(value: Double?): String =
            when {
                value == null || value < 0 -> "unknown"
                value < 50 -> "lt_50ms"
                value < 100 -> "50_100ms"
                value < 200 -> "100_200ms"
                value < 400 -> "200_400ms"
                else -> "ge_400ms"
            }

        private fun turnUsage(candidateType: String?): String =
            when (candidateType?.lowercase()) {
                "relay" -> "yes"
                "host", "srflx", "prflx" -> "no"
                else -> "unknown"
            }
    }
}

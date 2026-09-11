package com.minduel.app

import java.net.URI

/** Non-secret, build-variant-specific endpoints and local feature controls. */
data class LocalRuntimeConfiguration(
    val apiBaseUrl: URI,
    val websocketUrl: URI,
    val liveKitSignalUrl: URI,
    val turnIceUrls: List<URI>,
    val topology: LocalTopology,
    val allowLocalCleartext: Boolean,
    val networkLoggingEnabled: Boolean,
    val liveAudioEnabled: Boolean,
    val apiDnsOverride: String?,
) {
    init {
        require(apiBaseUrl.scheme in setOf("http", "https"))
        require(websocketUrl.scheme in setOf("ws", "wss"))
        require(liveKitSignalUrl.scheme in setOf("ws", "wss"))
        require(turnIceUrls.isNotEmpty())
        require(turnIceUrls.all { it.scheme in setOf("turn", "turns") })
        if (!allowLocalCleartext) {
            require(apiBaseUrl.scheme == "https")
            require(websocketUrl.scheme == "wss")
            require(liveKitSignalUrl.scheme == "wss")
        }
        require(turnIceUrls.none { it.userInfo != null }) {
            "TURN credentials must arrive in a short-lived backend media grant, not BuildConfig"
        }
    }

    internal companion object {
        fun fromBuildConfig(): LocalRuntimeConfiguration =
            LocalRuntimeConfiguration(
                apiBaseUrl = URI.create(BuildConfig.API_BASE_URL),
                websocketUrl = URI.create(BuildConfig.WEBSOCKET_URL),
                liveKitSignalUrl = URI.create(BuildConfig.LIVEKIT_SIGNAL_URL),
                turnIceUrls =
                    BuildConfig.TURN_ICE_URLS
                        .split(',')
                        .map(String::trim)
                        .filter(String::isNotEmpty)
                        .map(URI::create),
                topology = LocalTopology.valueOf(BuildConfig.LOCAL_TOPOLOGY),
                allowLocalCleartext = BuildConfig.ALLOW_LOCAL_CLEARTEXT,
                networkLoggingEnabled = BuildConfig.ENABLE_NETWORK_LOGGING,
                liveAudioEnabled = BuildConfig.ENABLE_LIVE_AUDIO,
                apiDnsOverride = BuildConfig.API_DNS_OVERRIDE.ifBlank { null },
            )
    }
}

enum class LocalTopology {
    EMULATOR,
    USB_REVERSE,
    LOCAL_TLS,
    PHYSICAL_LAN,
    REMOTE,
}

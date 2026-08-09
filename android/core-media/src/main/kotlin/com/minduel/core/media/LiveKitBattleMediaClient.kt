package com.minduel.core.media

import android.content.Context
import android.media.AudioManager
import com.twilio.audioswitch.AudioDevice
import io.livekit.android.ConnectOptions
import io.livekit.android.LiveKit
import io.livekit.android.RoomOptions
import io.livekit.android.e2ee.BaseKeyProvider
import io.livekit.android.e2ee.E2EEOptions
import io.livekit.android.events.RoomEvent
import io.livekit.android.room.Room
import io.livekit.android.room.participant.AudioTrackPublishDefaults
import io.livekit.android.room.participant.ConnectionQuality
import io.livekit.android.room.track.AudioTrack
import io.livekit.android.room.track.LocalAudioTrackOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import livekit.org.webrtc.PeerConnection
import livekit.org.webrtc.RTCStatsReport
import java.util.UUID

/** Audio-only, application-E2EE LiveKit client for one battle process lifetime. */
@Suppress("TooManyFunctions") // One lifecycle owner must release room, audio routing, E2EE, and metrics together.
public class LiveKitBattleMediaClient(
    context: Context,
    private val e2eeSession: BattleMediaE2eeSession = BattleMediaE2eeSession.create(),
) : AutoCloseable {
    private val appContext: Context = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableState = MutableStateFlow(BattleMediaState())
    private val mutableQualityReports = MutableSharedFlow<MediaQualityReport>(extraBufferCapacity = 8)
    private var room: Room? = null
    private var roomEventsJob: Job? = null
    private var qualityJob: Job? = null
    private var opponentAudioTrack: AudioTrack? = null
    private var audioDeviceListener: ((List<AudioDevice>, AudioDevice?) -> Unit)? = null
    private var audioFocusListener: AudioManager.OnAudioFocusChangeListener? = null

    public val state: StateFlow<BattleMediaState> = mutableState.asStateFlow()
    public val qualityReports: SharedFlow<MediaQualityReport> = mutableQualityReports.asSharedFlow()

    public val e2eePublicKey: String
        get() = e2eeSession.publicKey

    /**
     * Connects without activating the microphone. The caller must invoke [setMicrophoneEnabled]
     * only after explicit participant action and visible in-call UI.
     */
    @Suppress("TooGenericExceptionCaught") // Every connection failure requires identical sensitive-resource cleanup.
    public suspend fun connect(
        battleId: UUID,
        accountId: UUID,
        grant: BattleMediaGrant,
    ) {
        check(room == null) { "Media client is already connected" }
        require(grant.expiresAt.isAfter(java.time.OffsetDateTime.now())) { "Media grant has expired" }
        mutableState.value = BattleMediaState(connection = MediaConnectionState.CONNECTING)
        e2eeSession.acceptEnvelope(battleId, accountId, grant.e2eeEnvelope)
        val keyProvider = BaseKeyProvider()
        e2eeSession.installInto(keyProvider)

        val capture =
            LocalAudioTrackOptions(
                noiseSuppression = true,
                echoCancellation = true,
                autoGainControl = true,
                highPassFilter = true,
                typingNoiseDetection = false,
            )
        val publish =
            AudioTrackPublishDefaults(
                audioBitrate = OPUS_VOICE_BITRATE,
                dtx = true,
                red = true,
                preconnect = false,
            )
        val created =
            LiveKit.create(
                appContext,
                RoomOptions(
                    adaptiveStream = false,
                    dynacast = false,
                    e2eeOptions = E2EEOptions(keyProvider),
                    audioTrackCaptureDefaults = capture,
                    audioTrackPublishDefaults = publish,
                ),
            )
        try {
            configureAudio(created)
            observeRoom(created)
            created.connect(
                grant.serverUrl,
                grant.participantToken,
                ConnectOptions(
                    autoSubscribe = true,
                    iceServers = grant.iceServers.map(::toRtcIceServer),
                    audio = false,
                    video = false,
                ),
            )
            created.e2eeManager?.enableE2EE(true)
            room = created
            mutableState.update { it.copy(connection = MediaConnectionState.CONNECTED) }
        } catch (failure: Throwable) {
            roomEventsJob?.cancel()
            created.disconnect()
            created.release()
            e2eeSession.close()
            mutableState.update { it.copy(connection = MediaConnectionState.FAILED) }
            throw failure
        }
    }

    /** Enabling creates/publishes the microphone track and is allowed only for a visible user action. */
    public suspend fun setMicrophoneEnabled(
        enabled: Boolean,
        explicitUserAction: Boolean,
    ): Boolean {
        if (enabled) require(explicitUserAction) { "Microphone publishing requires an explicit user action" }
        val connected = checkNotNull(room) { "Media client is not connected" }
        val changed = connected.localParticipant.setMicrophoneEnabled(enabled)
        mutableState.update {
            it.copy(
                microphonePublished = it.microphonePublished || enabled && changed,
                muted = !enabled,
                interrupted = false,
            )
        }
        return changed
    }

    public fun selectAudioRoute(route: MediaAudioRoute): Boolean {
        val handler = room?.audioSwitchHandler
        val selected = handler?.availableAudioDevices?.firstOrNull { it.toRoute() == route }
        return if (handler != null && selected != null) {
            handler.selectDevice(selected)
            true
        } else {
            false
        }
    }

    public fun selectNextAudioRoute(): Boolean {
        val current = mutableState.value
        val routes = current.availableRoutes.sortedBy(MediaAudioRoute::ordinal)
        if (routes.isEmpty()) return false
        val nextIndex = (routes.indexOf(current.route).takeIf { it >= 0 } ?: -1).plus(1) % routes.size
        return selectAudioRoute(routes[nextIndex])
    }

    public fun muteImmediately() {
        room?.setMicrophoneMute(true)
        mutableState.update { it.copy(muted = true) }
    }

    override fun close() {
        val connected = room
        room = null
        roomEventsJob?.cancel()
        qualityJob?.cancel()
        connected?.audioSwitchHandler?.apply {
            audioDeviceListener?.let(::unregisterAudioDeviceChangeListener)
            audioFocusListener?.let(::unregisterOnAudioFocusChangeListener)
            stop()
        }
        audioDeviceListener = null
        audioFocusListener = null
        opponentAudioTrack = null
        connected?.setMicrophoneMute(true)
        connected?.disconnect()
        connected?.release()
        e2eeSession.close()
        mutableState.value = BattleMediaState()
        scope.cancel()
    }

    override fun toString(): String = "LiveKitBattleMediaClient(REDACTED)"

    private fun toRtcIceServer(server: BattleMediaGrant.IceServer): PeerConnection.IceServer {
        val builder = PeerConnection.IceServer.builder(server.urls)
        server.username?.let(builder::setUsername)
        server.credential?.let(builder::setPassword)
        return builder.createIceServer()
    }

    private fun configureAudio(created: Room) {
        created.audioSwitchHandler?.apply {
            manageAudioFocus = true
            audioMode = AudioManager.MODE_IN_COMMUNICATION
            focusMode = AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
            forceHandleAudioRouting = true
            val deviceListener: (List<AudioDevice>, AudioDevice?) -> Unit = { devices, selected ->
                mutableState.update {
                    it.copy(
                        route = selected?.toRoute() ?: MediaAudioRoute.NONE,
                        availableRoutes = devices.map { device -> device.toRoute() }.toSet(),
                    )
                }
            }
            val focusListener =
                AudioManager.OnAudioFocusChangeListener { focus ->
                    when (focus) {
                        AudioManager.AUDIOFOCUS_LOSS,
                        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
                        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK,
                        -> {
                            created.setMicrophoneMute(true)
                            mutableState.update { it.copy(muted = true, interrupted = true) }
                        }
                        AudioManager.AUDIOFOCUS_GAIN -> mutableState.update { it.copy(interrupted = false) }
                    }
                }
            audioDeviceListener = deviceListener
            audioFocusListener = focusListener
            registerAudioDeviceChangeListener(deviceListener)
            registerOnAudioFocusChangeListener(focusListener)
        }
    }

    private fun observeRoom(created: Room) {
        roomEventsJob?.cancel()
        roomEventsJob =
            scope.launch {
                created.events.events.collect { event ->
                    when (event) {
                        is RoomEvent.Reconnecting -> {
                            created.setMicrophoneMute(true)
                            mutableState.update {
                                it.copy(
                                    connection = MediaConnectionState.RECONNECTING,
                                    muted = true,
                                    reconnectCount = it.reconnectCount + 1,
                                )
                            }
                        }
                        is RoomEvent.Reconnected -> mutableState.update { it.copy(connection = MediaConnectionState.CONNECTED) }
                        is RoomEvent.Disconnected -> mutableState.update { it.copy(connection = MediaConnectionState.DISCONNECTED) }
                        is RoomEvent.TrackSubscribed -> {
                            val audioTrack = event.track as? AudioTrack
                            if (audioTrack != null) {
                                audioTrack.start()
                                opponentAudioTrack = audioTrack
                                startQualityCollection(audioTrack)
                                mutableState.update { it.copy(opponentAudioSubscribed = true) }
                            }
                        }
                        is RoomEvent.TrackUnsubscribed -> {
                            val audioTrack = event.track as? AudioTrack
                            if (audioTrack != null) {
                                opponentAudioTrack = null
                                qualityJob?.cancel()
                                mutableState.update { it.copy(opponentAudioSubscribed = false) }
                            }
                        }
                        is RoomEvent.ConnectionQualityChanged -> updateQuality(event.quality)
                        else -> Unit
                    }
                }
            }
    }

    private fun updateQuality(quality: ConnectionQuality) {
        val bucket =
            when (quality) {
                ConnectionQuality.EXCELLENT -> MediaQualityBucket.EXCELLENT
                ConnectionQuality.GOOD -> MediaQualityBucket.GOOD
                ConnectionQuality.POOR -> MediaQualityBucket.POOR
                ConnectionQuality.LOST -> MediaQualityBucket.LOST
                ConnectionQuality.UNKNOWN -> MediaQualityBucket.UNKNOWN
            }
        mutableState.update { current ->
            current.copy(quality = bucket)
        }
    }

    private fun startQualityCollection(track: AudioTrack) {
        qualityJob?.cancel()
        qualityJob =
            scope.launch {
                while (opponentAudioTrack === track) {
                    delay(QUALITY_SAMPLE_INTERVAL_MILLIS)
                    track.getRTCStats { report -> mutableQualityReports.tryEmit(report.toQualityReport()) }
                }
            }
    }

    private fun RTCStatsReport.toQualityReport(): MediaQualityReport {
        val inbound =
            statsMap.values.firstOrNull { stat ->
                stat.type == "inbound-rtp" && (stat.members["kind"] == "audio" || stat.members["mediaType"] == "audio")
            }
        val received = (inbound?.members?.get("packetsReceived") as? Number)?.toDouble()
        val lost = (inbound?.members?.get("packetsLost") as? Number)?.toDouble()
        val lossRatio =
            if (received != null && lost != null && received + lost > 0) {
                (lost / (received + lost)).coerceIn(0.0, 1.0)
            } else {
                null
            }
        val jitterMs = (inbound?.members?.get("jitter") as? Number)?.toDouble()?.times(1_000)
        val selectedPair =
            statsMap.values.firstOrNull { stat ->
                stat.type == "candidate-pair" &&
                    (stat.members["selected"] == true || stat.members["nominated"] == true) &&
                    stat.members["state"] == "succeeded"
            }
        val rttMs = (selectedPair?.members?.get("currentRoundTripTime") as? Number)?.toDouble()?.times(1_000)
        val candidateId = selectedPair?.members?.get("localCandidateId") as? String
        val candidateType = candidateId?.let(statsMap::get)?.members?.get("candidateType") as? String
        return MediaQualityReport.from(lossRatio, jitterMs, rttMs, candidateType)
    }

    private fun AudioDevice.toRoute(): MediaAudioRoute =
        when (this) {
            is AudioDevice.Speakerphone -> MediaAudioRoute.SPEAKER
            is AudioDevice.Earpiece -> MediaAudioRoute.EARPIECE
            is AudioDevice.WiredHeadset -> MediaAudioRoute.WIRED_HEADSET
            is AudioDevice.BluetoothHeadset -> MediaAudioRoute.BLUETOOTH
        }

    public companion object {
        /** Opus voice bitrate; WebRTC microphone capture remains mono for this audio-only client. */
        public const val OPUS_VOICE_BITRATE: Int = 32_000
        private const val QUALITY_SAMPLE_INTERVAL_MILLIS: Long = 15_000
    }
}

/** Creates process-scoped E2EE media clients without retaining credentials between battles. */
public class BattleMediaClientFactory(
    context: Context,
) {
    private val appContext: Context = context.applicationContext

    public fun create(): LiveKitBattleMediaClient = LiveKitBattleMediaClient(appContext)
}

/** Secret-bearing grant model with an intentionally redacted string representation. */
public class BattleMediaGrant(
    public val serverUrl: String,
    public val roomName: String,
    public val participantToken: String,
    public val expiresAt: java.time.OffsetDateTime,
    public val e2eeEnvelope: String,
    public val iceServers: List<IceServer>,
) {
    public class IceServer(
        public val urls: List<String>,
        public val username: String?,
        public val credential: String?,
    ) {
        override fun toString(): String = "IceServer(urls=${urls.size}, credentials=REDACTED)"
    }

    override fun toString(): String = "BattleMediaGrant(roomName=REDACTED, credentials=REDACTED)"
}

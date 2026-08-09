package com.minduel.core.realtime

import com.minduel.core.realtime.command.AckCommand
import com.minduel.core.realtime.command.HeartbeatClientState
import com.minduel.core.realtime.command.HeartbeatCommand
import com.minduel.core.realtime.event.AnswerCompletedEvent
import com.minduel.core.realtime.event.AnswerTurnStartedEvent
import com.minduel.core.realtime.event.BattleResultReadyEvent
import com.minduel.core.realtime.event.BattleTerminatedEvent
import com.minduel.core.realtime.event.BothScoresLockedEvent
import com.minduel.core.realtime.event.CompetitionOptionsEvent
import com.minduel.core.realtime.event.CompetitionSelectedEvent
import com.minduel.core.realtime.event.ExperienceUpdatedEvent
import com.minduel.core.realtime.event.FairnessResponseAcceptedEvent
import com.minduel.core.realtime.event.MatchFoundEvent
import com.minduel.core.realtime.event.MatchReleasedEvent
import com.minduel.core.realtime.event.MediaGrantReadyEvent
import com.minduel.core.realtime.event.PeerScoreAcceptedEvent
import com.minduel.core.realtime.event.QueueJoinedEvent
import com.minduel.core.realtime.event.RoundCompletedEvent
import com.minduel.core.realtime.event.RoundDiscussionStartedEvent
import com.minduel.core.realtime.event.RoundStartedEvent
import com.minduel.core.realtime.event.ScoresRevealedEvent
import com.minduel.core.realtime.event.StateSnapshotEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.net.URI
import java.time.OffsetDateTime
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

public enum class RealtimeConnectionState { DISCONNECTED, CONNECTING, CONNECTED, RECOVERING }

public data class RealtimeEnvelope(
    val schemaVersion: String,
    val eventId: UUID,
    val type: String,
    val battleId: UUID,
    val sequence: Long,
    val serverTime: OffsetDateTime,
    val correlationId: UUID,
    val event: Any,
)

public data class SequenceGap(
    val battleId: UUID,
    val afterSequence: Long,
    val receivedSequence: Long,
)

/** Strict parser: the common envelope and the event-specific closed object are both validated. */
public object RealtimeEnvelopeParser {
    private val fields = setOf("schemaVersion", "eventId", "type", "battleId", "sequence", "serverTime", "correlationId", "payload")

    @Suppress("CyclomaticComplexMethod") // Closed event-type dispatch is intentionally exhaustive and fail-closed.
    public fun parse(raw: String): RealtimeEnvelope {
        val json = Json.parseToJsonElement(raw).jsonObject
        require(json.keys == fields) { "Unexpected realtime envelope fields" }
        require(json.getValue("schemaVersion").jsonPrimitive.content == SUPPORTED_SCHEMA_VERSION) {
            "Unsupported realtime schema version"
        }
        val type = json.getValue("type").jsonPrimitive.content
        val event =
            when (type) {
                "QUEUE_JOINED" -> QueueJoinedEvent.fromJsonString(raw)
                "MATCH_FOUND" -> MatchFoundEvent.fromJsonString(raw)
                "MATCH_RELEASED" -> MatchReleasedEvent.fromJsonString(raw)
                "MEDIA_GRANT_READY" -> MediaGrantReadyEvent.fromJsonString(raw)
                "COMPETITION_OPTIONS" -> CompetitionOptionsEvent.fromJsonString(raw)
                "COMPETITION_SELECTED" -> CompetitionSelectedEvent.fromJsonString(raw)
                "ROUND_STARTED" -> RoundStartedEvent.fromJsonString(raw)
                "ANSWER_TURN_STARTED" -> AnswerTurnStartedEvent.fromJsonString(raw)
                "ANSWER_COMPLETED" -> AnswerCompletedEvent.fromJsonString(raw)
                "PEER_SCORE_ACCEPTED" -> PeerScoreAcceptedEvent.fromJsonString(raw)
                "BOTH_SCORES_LOCKED" -> BothScoresLockedEvent.fromJsonString(raw)
                "SCORES_REVEALED" -> ScoresRevealedEvent.fromJsonString(raw)
                "FAIRNESS_RESPONSE_ACCEPTED" -> FairnessResponseAcceptedEvent.fromJsonString(raw)
                "ROUND_DISCUSSION_STARTED" -> RoundDiscussionStartedEvent.fromJsonString(raw)
                "ROUND_COMPLETED" -> RoundCompletedEvent.fromJsonString(raw)
                "STATE_SNAPSHOT" -> StateSnapshotEvent.fromJsonString(raw)
                "BATTLE_RESULT_READY" -> BattleResultReadyEvent.fromJsonString(raw)
                "EXPERIENCE_UPDATED" -> ExperienceUpdatedEvent.fromJsonString(raw)
                "BATTLE_TERMINATED" -> BattleTerminatedEvent.fromJsonString(raw)
                else -> throw IllegalArgumentException("Unsupported realtime event type")
            }
        return RealtimeEnvelope(
            schemaVersion = json.getValue("schemaVersion").jsonPrimitive.content,
            eventId = UUID.fromString(json.getValue("eventId").jsonPrimitive.content),
            type = type,
            battleId = UUID.fromString(json.getValue("battleId").jsonPrimitive.content),
            sequence =
                json
                    .getValue("sequence")
                    .jsonPrimitive.content
                    .toLong(),
            serverTime = OffsetDateTime.parse(json.getValue("serverTime").jsonPrimitive.content),
            correlationId = UUID.fromString(json.getValue("correlationId").jsonPrimitive.content),
            event = event,
        ).also { require(it.sequence >= 0) }
    }

    private const val SUPPORTED_SCHEMA_VERSION: String = "1.0"
}

/** One authenticated participant socket with ordered parsing, ACK, replay cursor and reconnect. */
public class MinduelRealtimeClient(
    private val httpClient: OkHttpClient,
    private val endpoint: URI,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : AutoCloseable {
    private val incoming = Channel<String>(Channel.BUFFERED)
    private val cursor = SequenceCursor()
    private val intentionalClose = AtomicBoolean(false)
    private val mutableConnection = MutableStateFlow(RealtimeConnectionState.DISCONNECTED)
    private val mutableEvents = MutableSharedFlow<RealtimeEnvelope>(extraBufferCapacity = 64)
    private val mutableGaps = MutableSharedFlow<SequenceGap>(extraBufferCapacity = 4)
    private var socket: WebSocket? = null
    private var accessToken: String? = null
    private var reconnectJob: Job? = null
    private var heartbeatJob: Job? = null
    private var lastBattleId: UUID? = null
    private var reconnectAttempt: Int = 0

    public val connection: StateFlow<RealtimeConnectionState> = mutableConnection.asStateFlow()
    public val events: SharedFlow<RealtimeEnvelope> = mutableEvents.asSharedFlow()
    public val gaps: SharedFlow<SequenceGap> = mutableGaps.asSharedFlow()

    init {
        require(endpoint.scheme in setOf("ws", "wss") && endpoint.userInfo == null)
        scope.launch { processIncoming() }
    }

    @Synchronized
    public fun connect(token: String) {
        require(token.isNotBlank())
        val credentialChanged = accessToken != null && accessToken != token
        accessToken = token
        intentionalClose.set(false)
        if (credentialChanged) {
            heartbeatJob?.cancel()
            socket?.close(NORMAL_CLOSE, "credential rotated")
            socket = null
        }
        if (socket != null || mutableConnection.value == RealtimeConnectionState.CONNECTING) return
        openSocket()
    }

    public fun send(commandJson: String): Boolean = socket?.send(commandJson) == true

    public fun restoreCursor(sequence: Long) {
        cursor.restore(sequence)
        mutableConnection.value = RealtimeConnectionState.RECOVERING
        heartbeatJob?.cancel()
        socket?.close(RECOVERY_RECONNECT, "snapshot recovered")
        socket = null
        scheduleReconnect()
    }

    public fun disconnect() {
        intentionalClose.set(true)
        reconnectJob?.cancel()
        heartbeatJob?.cancel()
        socket?.close(NORMAL_CLOSE, "participant disconnect")
        socket = null
        mutableConnection.value = RealtimeConnectionState.DISCONNECTED
    }

    override fun close() {
        disconnect()
        incoming.close()
        scope.cancel()
    }

    private fun openSocket() {
        val token = accessToken ?: return
        mutableConnection.value = RealtimeConnectionState.CONNECTING
        val httpEndpoint = endpoint.toString().replaceFirst("ws:", "http:").replaceFirst("wss:", "https:")
        val urlBuilder = httpEndpoint.toHttpUrl().newBuilder()
        val resumeBattle = lastBattleId
        val resumeSequence = cursor.acknowledged
        if (resumeBattle != null && resumeSequence >= 0) {
            urlBuilder.addQueryParameter("battleId", resumeBattle.toString())
            urlBuilder.addQueryParameter("afterSequence", resumeSequence.toString())
        }
        val request =
            Request
                .Builder()
                .url(urlBuilder.build())
                .header("Authorization", "Bearer $token")
                .header("Sec-WebSocket-Protocol", SUBPROTOCOL)
                .header("X-Correlation-Id", UUID.randomUUID().toString())
                .build()
        socket = httpClient.newWebSocket(request, Listener())
    }

    @Suppress("LoopWithTooManyJumpStatements") // Invalid, duplicate, and gapped frames each have distinct handling.
    private suspend fun processIncoming() {
        for (raw in incoming) {
            val envelope =
                runCatching { RealtimeEnvelopeParser.parse(raw) }.getOrElse {
                    socket?.close(POLICY_VIOLATION, "invalid envelope")
                    continue
                }
            lastBattleId = envelope.battleId
            if (envelope.sequence <= cursor.acknowledged) {
                acknowledge(envelope)
                continue
            }
            if (envelope.sequence > cursor.acknowledged + 1) {
                mutableConnection.value = RealtimeConnectionState.RECOVERING
                mutableGaps.emit(SequenceGap(envelope.battleId, cursor.acknowledged, envelope.sequence))
                continue
            }
            cursor.acknowledge(envelope.sequence)
            mutableEvents.emit(envelope)
            acknowledge(envelope)
        }
    }

    private fun acknowledge(envelope: RealtimeEnvelope) {
        send(
            AckCommand(
                envelope.schemaVersion,
                UUID.randomUUID(),
                envelope.battleId,
                envelope.sequence,
                OffsetDateTime.now(),
                envelope.sequence,
            ).toJsonString(),
        )
    }

    private fun scheduleReconnect() {
        if (intentionalClose.get() || reconnectJob?.isActive == true) return
        reconnectJob =
            scope.launch {
                val seconds = (1L shl reconnectAttempt.coerceAtMost(5)).coerceAtMost(MAX_RECONNECT_SECONDS)
                reconnectAttempt += 1
                delay(seconds * 1_000)
                if (isActive && !intentionalClose.get()) openSocket()
            }
    }

    private fun startHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob =
            scope.launch {
                while (isActive) {
                    delay(HEARTBEAT_MILLIS)
                    sendCursorHeartbeat()
                }
            }
    }

    private fun sendCursorHeartbeat() {
        val battleId = lastBattleId ?: return
        val sequence = cursor.acknowledged.takeIf { it >= 0 } ?: return
        send(
            HeartbeatCommand(
                SCHEMA_VERSION,
                UUID.randomUUID(),
                battleId,
                sequence,
                OffsetDateTime.now(),
                sequence,
                HeartbeatClientState.ACTIVE,
            ).toJsonString(),
        )
    }

    private inner class Listener : WebSocketListener() {
        override fun onOpen(
            webSocket: WebSocket,
            response: Response,
        ) {
            socket = webSocket
            reconnectAttempt = 0
            mutableConnection.value = RealtimeConnectionState.CONNECTED
            sendCursorHeartbeat()
            startHeartbeat()
        }

        override fun onMessage(
            webSocket: WebSocket,
            text: String,
        ) {
            if (!incoming.trySend(text).isSuccess) webSocket.close(POLICY_VIOLATION, "slow consumer")
        }

        override fun onMessage(
            webSocket: WebSocket,
            bytes: ByteString,
        ) {
            webSocket.close(POLICY_VIOLATION, "binary frames unsupported")
        }

        override fun onClosed(
            webSocket: WebSocket,
            code: Int,
            reason: String,
        ) {
            socket = null
            mutableConnection.value = RealtimeConnectionState.DISCONNECTED
            scheduleReconnect()
        }

        override fun onFailure(
            webSocket: WebSocket,
            t: Throwable,
            response: Response?,
        ) {
            socket = null
            mutableConnection.value = RealtimeConnectionState.DISCONNECTED
            scheduleReconnect()
        }
    }

    private companion object {
        const val SCHEMA_VERSION = "1.0"
        const val SUBPROTOCOL = "minduel.v1"
        const val NORMAL_CLOSE = 1000
        const val RECOVERY_RECONNECT = 1012
        const val POLICY_VIOLATION = 1008
        const val HEARTBEAT_MILLIS = 20_000L
        const val MAX_RECONNECT_SECONDS = 30L
    }
}

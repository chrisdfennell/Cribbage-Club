package com.example.multiplayer

import android.util.Log
import com.example.model.CribbageRoom
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Production OkHttp WebSocket client for real-time 2-player Cribbage rooms.
 *
 * Features:
 * - Structured JSON frame messaging (CREATE_ROOM, JOIN_ROOM, DISCARD_TO_CRIB, PLAY_CARD, DECLARE_GO, ACK_SHOW)
 * - Heartbeat PING/PONG every 15s with live round-trip latency (RTT) calculation
 * - Exponential backoff automatic reconnection (1s -> 2s -> 4s -> 8s -> 15s cap) with stateVersion resync
 * - Outbound frame queue while socket is connecting/reconnecting
 */
class WebSocketGameTransport(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .pingInterval(25, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .connectTimeout(10, TimeUnit.SECONDS)
        .build()
) : RealtimeGameTransport {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val seqGenerator = AtomicLong(1L)

    private val _connectionState =
        MutableStateFlow<TransportConnectionState>(TransportConnectionState.Disconnected)
    override val connectionState: StateFlow<TransportConnectionState> = _connectionState.asStateFlow()

    private val _roomState = MutableStateFlow<CribbageRoom?>(null)
    override val roomState: StateFlow<CribbageRoom?> = _roomState.asStateFlow()

    private val _protocolLog = MutableStateFlow<List<ProtocolLogEntry>>(emptyList())
    override val protocolLog: StateFlow<List<ProtocolLogEntry>> = _protocolLog.asStateFlow()

    private val _opponentOnline = MutableStateFlow(false)
    override val opponentOnline: StateFlow<Boolean> = _opponentOnline.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private var activeSocket: WebSocket? = null
    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null

    private var currentServerUrl: String = ""
    private var currentRoomCode: String = ""
    private var currentPlayerUid: String = ""
    private var currentDisplayName: String = ""
    private var currentTargetScore: Int = 121
    private var isHostSession: Boolean = false
    private var reconnectAttempt: Int = 0
    private var manuallyClosed: Boolean = false

    private val pendingFrames = ArrayDeque<ClientFrame>()

    fun connectAndCreateRoom(
        serverUrl: String,
        roomCode: String,
        playerUid: String,
        displayName: String,
        targetScore: Int
    ) {
        startSession(
            serverUrl = serverUrl,
            roomCode = roomCode,
            playerUid = playerUid,
            displayName = displayName,
            targetScore = targetScore,
            host = true
        )
    }

    fun connectAndJoinRoom(
        serverUrl: String,
        roomCode: String,
        playerUid: String,
        displayName: String
    ) {
        startSession(
            serverUrl = serverUrl,
            roomCode = roomCode,
            playerUid = playerUid,
            displayName = displayName,
            targetScore = 121,
            host = false
        )
    }

    private fun startSession(
        serverUrl: String,
        roomCode: String,
        playerUid: String,
        displayName: String,
        targetScore: Int,
        host: Boolean
    ) {
        disconnect()
        manuallyClosed = false
        currentServerUrl = serverUrl.trim()
        currentRoomCode = roomCode.trim().uppercase()
        currentPlayerUid = playerUid
        currentDisplayName = displayName
        currentTargetScore = targetScore
        isHostSession = host
        reconnectAttempt = 0
        _lastError.value = null

        if (!currentServerUrl.startsWith("ws://") && !currentServerUrl.startsWith("wss://")) {
            val msg = "WebSocket URL must start with ws:// or wss://"
            _connectionState.value = TransportConnectionState.Error(msg)
            _lastError.value = msg
            appendLog("SYS", "VALIDATION_ERROR", msg)
            return
        }

        openSocket()
    }

    private fun openSocket() {
        _connectionState.value = if (reconnectAttempt == 0) {
            TransportConnectionState.Connecting
        } else {
            TransportConnectionState.Reconnecting(reconnectAttempt, computeBackoffMs(reconnectAttempt))
        }

        val separator = if (currentServerUrl.contains("?")) "&" else "?"
        val fullUrl = "${currentServerUrl}${separator}room=${currentRoomCode}&uid=${currentPlayerUid}"
        appendLog("SYS", "CONNECT", fullUrl)

        val request = try {
            Request.Builder()
                .url(fullUrl)
                .header("X-Cribbage-Protocol", "1.0")
                .build()
        } catch (e: Exception) {
            val msg = "Invalid WebSocket endpoint: ${e.message}"
            _connectionState.value = TransportConnectionState.Error(msg)
            _lastError.value = msg
            return
        }

        activeSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                reconnectAttempt = 0
                _connectionState.value = TransportConnectionState.Connected(latencyMs = null)
                appendLog("SYS", "OPEN", "WebSocket handshake complete (HTTP ${response.code})")

                // Initial handshake frame: CREATE_ROOM for first host connect, JOIN_ROOM for guest or reconnect
                val handshakeFrame = if (isHostSession && _roomState.value == null) {
                    ClientFrame.CreateRoom(
                        roomCode = currentRoomCode,
                        playerUid = currentPlayerUid,
                        displayName = currentDisplayName,
                        targetScore = currentTargetScore,
                        clientSeq = seqGenerator.getAndIncrement()
                    )
                } else {
                    ClientFrame.JoinRoom(
                        roomCode = currentRoomCode,
                        playerUid = currentPlayerUid,
                        displayName = currentDisplayName,
                        lastKnownVersion = _roomState.value?.stateVersion ?: -1,
                        clientSeq = seqGenerator.getAndIncrement()
                    )
                }
                sendNowOrQueue(handshakeFrame)
                flushPendingFrames()
                startHeartbeat()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val decoded = RoomProtocolCodec.decodeServerFrame(text)
                when (decoded) {
                    is ServerFrame.StateSync -> {
                        val currentVer = _roomState.value?.stateVersion ?: -1
                        if (decoded.room.stateVersion >= currentVer) {
                            _roomState.value = decoded.room
                            _opponentOnline.value = decoded.room.memberUids.size == 2
                        }
                        appendLog(
                            "IN",
                            "STATE_SYNC",
                            "v${decoded.room.stateVersion} • ${decoded.room.status} • ${decoded.room.lastActionSummary}"
                        )
                    }
                    is ServerFrame.TurnRejected -> {
                        _lastError.value = decoded.reason
                        decoded.latestRoom?.let { _roomState.value = it }
                        appendLog("IN", "TURN_REJECTED", decoded.reason)
                    }
                    is ServerFrame.PlayerPresence -> {
                        if (decoded.uid != currentPlayerUid) {
                            _opponentOnline.value = decoded.online
                        }
                        appendLog("IN", "PLAYER_PRESENCE", "${decoded.uid}: online=${decoded.online}")
                    }
                    is ServerFrame.Pong -> {
                        val rtt = (System.currentTimeMillis() - decoded.sentAtMs).coerceAtLeast(0L)
                        _connectionState.value = TransportConnectionState.Connected(latencyMs = rtt)
                    }
                    is ServerFrame.Error -> {
                        _lastError.value = decoded.message
                        appendLog("IN", "ERROR:${decoded.code}", decoded.message)
                    }
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                appendLog("SYS", "CLOSING", "code=$code reason=$reason")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                heartbeatJob?.cancel()
                if (!manuallyClosed) {
                    scheduleReconnect("Socket closed ($code)")
                } else {
                    _connectionState.value = TransportConnectionState.Disconnected
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                heartbeatJob?.cancel()
                Log.w(TAG, "WebSocket failure: ${t.message}")
                val reason = t.localizedMessage ?: "Connection lost"
                appendLog("SYS", "FAILURE", reason)
                if (!manuallyClosed) {
                    scheduleReconnect(reason)
                }
            }
        })
    }

    fun sendDiscard(seat: Int, cards: List<String>, expectedVersion: Int) {
        sendNowOrQueue(
            ClientFrame.DiscardToCrib(
                roomCode = currentRoomCode,
                seat = seat,
                cards = cards,
                expectedVersion = expectedVersion,
                clientSeq = seqGenerator.getAndIncrement()
            )
        )
    }

    fun sendPlayCard(seat: Int, cardCode: String, expectedVersion: Int) {
        sendNowOrQueue(
            ClientFrame.PlayCard(
                roomCode = currentRoomCode,
                seat = seat,
                cardCode = cardCode,
                expectedVersion = expectedVersion,
                clientSeq = seqGenerator.getAndIncrement()
            )
        )
    }

    fun sendDeclareGo(seat: Int, expectedVersion: Int) {
        sendNowOrQueue(
            ClientFrame.DeclareGo(
                roomCode = currentRoomCode,
                seat = seat,
                expectedVersion = expectedVersion,
                clientSeq = seqGenerator.getAndIncrement()
            )
        )
    }

    fun sendAckShow(seat: Int, expectedVersion: Int) {
        sendNowOrQueue(
            ClientFrame.AckShow(
                roomCode = currentRoomCode,
                seat = seat,
                expectedVersion = expectedVersion,
                clientSeq = seqGenerator.getAndIncrement()
            )
        )
    }

    fun sendLeave(seat: Int, playerName: String) {
        sendNowOrQueue(
            ClientFrame.LeaveRoom(
                roomCode = currentRoomCode,
                seat = seat,
                playerName = playerName,
                clientSeq = seqGenerator.getAndIncrement()
            )
        )
    }

    fun clearError() {
        _lastError.value = null
    }

    private fun sendNowOrQueue(frame: ClientFrame) {
        val encoded = RoomProtocolCodec.encodeClientFrame(frame)
        val socket = activeSocket
        if (socket != null && _connectionState.value is TransportConnectionState.Connected) {
            val sent = socket.send(encoded)
            if (sent) {
                if (frame !is ClientFrame.Ping) {
                    appendLog("OUT", frame.type, encoded.take(140))
                }
            } else {
                synchronized(pendingFrames) { pendingFrames.addLast(frame) }
            }
        } else if (frame !is ClientFrame.Ping) {
            synchronized(pendingFrames) {
                if (pendingFrames.size < 16) pendingFrames.addLast(frame)
            }
            appendLog("SYS", "QUEUED", "${frame.type} queued pending reconnect")
        }
    }

    private fun flushPendingFrames() {
        val toSend = synchronized(pendingFrames) {
            val copy = pendingFrames.toList()
            pendingFrames.clear()
            copy
        }
        toSend.forEach { sendNowOrQueue(it) }
    }

    private fun startHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive && !manuallyClosed) {
                delay(HEARTBEAT_INTERVAL_MS)
                sendNowOrQueue(
                    ClientFrame.Ping(
                        roomCode = currentRoomCode,
                        sentAtMs = System.currentTimeMillis(),
                        clientSeq = seqGenerator.getAndIncrement()
                    )
                )
            }
        }
    }

    private fun scheduleReconnect(reason: String) {
        if (reconnectAttempt >= MAX_RECONNECT_ATTEMPTS) {
            val msg = "Unable to reach WebSocket server after $MAX_RECONNECT_ATTEMPTS tries ($reason)."
            _connectionState.value = TransportConnectionState.Error(msg)
            _lastError.value = msg
            return
        }
        reconnectAttempt++
        val delayMs = computeBackoffMs(reconnectAttempt)
        _connectionState.value = TransportConnectionState.Reconnecting(reconnectAttempt, delayMs)
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(delayMs)
            if (!manuallyClosed) {
                openSocket()
            }
        }
    }

    private fun computeBackoffMs(attempt: Int): Long {
        val exp = 1000L shl (attempt - 1).coerceAtMost(4)
        return exp.coerceAtMost(15_000L)
    }

    private fun appendLog(direction: String, frameType: String, detail: String) {
        _protocolLog.update { current ->
            (listOf(ProtocolLogEntry(direction, frameType, detail)) + current).take(25)
        }
    }

    override fun disconnect() {
        manuallyClosed = true
        heartbeatJob?.cancel()
        reconnectJob?.cancel()
        activeSocket?.close(1000, "Client left room")
        activeSocket = null
        synchronized(pendingFrames) { pendingFrames.clear() }
        _roomState.value = null
        _opponentOnline.value = false
        _connectionState.value = TransportConnectionState.Disconnected
    }

    private companion object {
        const val TAG = "WebSocketTransport"
        const val HEARTBEAT_INTERVAL_MS = 15_000L
        const val MAX_RECONNECT_ATTEMPTS = 5
    }
}

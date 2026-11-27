package com.example.multiplayer

import com.example.model.CribbageRoom
import kotlinx.coroutines.flow.StateFlow

enum class TransportMode(val label: String, val subtitle: String) {
    CLOUD_FIRESTORE(
        label = "Cloud Realtime",
        subtitle = "Instant Firestore snapshot sync (zero setup)"
    ),
    WEBSOCKET_RELAY(
        label = "WebSocket Server",
        subtitle = "Custom ws:// or wss:// room server"
    )
}

sealed interface TransportConnectionState {
    data object Disconnected : TransportConnectionState
    data object Connecting : TransportConnectionState
    data class Connected(val latencyMs: Long? = null) : TransportConnectionState
    data class Reconnecting(val attempt: Int, val nextRetryMs: Long) : TransportConnectionState
    data class Error(val message: String) : TransportConnectionState
}

data class ProtocolLogEntry(
    val direction: String, // "OUT" or "IN" or "SYS"
    val frameType: String,
    val detail: String,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Transport-agnostic multiplayer session contract implemented by both
 * Firestore snapshot sync and OkHttp WebSocket room relay.
 */
interface RealtimeGameTransport {
    val connectionState: StateFlow<TransportConnectionState>
    val roomState: StateFlow<CribbageRoom?>
    val protocolLog: StateFlow<List<ProtocolLogEntry>>
    val opponentOnline: StateFlow<Boolean>

    fun disconnect()
}

package com.example.multiplayer

import com.example.model.CribbageRoom
import com.example.model.RoomStatus
import com.example.model.RoundState
import org.json.JSONArray
import org.json.JSONObject

/**
 * WebSocket JSON Wire Protocol for Real-Time 2-Player Cribbage Rooms.
 *
 * Architecture Overview:
 * - Room Multiplexing: Clients connect to `wss://<host>/ws/cribbage?room=<CODE>&uid=<UID>`
 * - Authoritative State Sync: Every mutation carries `expectedVersion` (optimistic concurrency).
 *   The room coordinator validates turn ownership, applies CribbageEngine rules, increments
 *   `stateVersion`, and broadcasts `STATE_SYNC` to both connected sockets.
 * - Disconnect Recovery: Heartbeat `PING`/`PONG` every 15s detects silent drops; reconnecting
 *   clients send `JOIN_ROOM` with `lastKnownVersion` to receive the latest `STATE_SYNC`.
 */
sealed interface ClientFrame {
    val type: String
    val roomCode: String
    val clientSeq: Long

    data class CreateRoom(
        override val roomCode: String,
        val playerUid: String,
        val displayName: String,
        val targetScore: Int,
        override val clientSeq: Long
    ) : ClientFrame {
        override val type: String = "CREATE_ROOM"
    }

    data class JoinRoom(
        override val roomCode: String,
        val playerUid: String,
        val displayName: String,
        val lastKnownVersion: Int = -1,
        override val clientSeq: Long
    ) : ClientFrame {
        override val type: String = "JOIN_ROOM"
    }

    data class DiscardToCrib(
        override val roomCode: String,
        val seat: Int,
        val cards: List<String>,
        val expectedVersion: Int,
        override val clientSeq: Long
    ) : ClientFrame {
        override val type: String = "DISCARD_TO_CRIB"
    }

    data class PlayCard(
        override val roomCode: String,
        val seat: Int,
        val cardCode: String,
        val expectedVersion: Int,
        override val clientSeq: Long
    ) : ClientFrame {
        override val type: String = "PLAY_CARD"
    }

    data class DeclareGo(
        override val roomCode: String,
        val seat: Int,
        val expectedVersion: Int,
        override val clientSeq: Long
    ) : ClientFrame {
        override val type: String = "DECLARE_GO"
    }

    data class AckShow(
        override val roomCode: String,
        val seat: Int,
        val expectedVersion: Int,
        override val clientSeq: Long
    ) : ClientFrame {
        override val type: String = "ACK_SHOW"
    }

    data class LeaveRoom(
        override val roomCode: String,
        val seat: Int,
        val playerName: String,
        override val clientSeq: Long
    ) : ClientFrame {
        override val type: String = "LEAVE_ROOM"
    }

    data class Ping(
        override val roomCode: String,
        val sentAtMs: Long,
        override val clientSeq: Long
    ) : ClientFrame {
        override val type: String = "PING"
    }
}

sealed interface ServerFrame {
    data class StateSync(val room: CribbageRoom) : ServerFrame
    data class TurnRejected(val reason: String, val latestRoom: CribbageRoom?) : ServerFrame
    data class PlayerPresence(val uid: String, val online: Boolean) : ServerFrame
    data class Pong(val sentAtMs: Long) : ServerFrame
    data class Error(val code: String, val message: String) : ServerFrame
}

object RoomProtocolCodec {

    fun encodeClientFrame(frame: ClientFrame): String {
        val json = JSONObject().apply {
            put("type", frame.type)
            put("roomCode", frame.roomCode)
            put("clientSeq", frame.clientSeq)
            when (frame) {
                is ClientFrame.CreateRoom -> {
                    put("playerUid", frame.playerUid)
                    put("displayName", frame.displayName)
                    put("targetScore", frame.targetScore)
                }
                is ClientFrame.JoinRoom -> {
                    put("playerUid", frame.playerUid)
                    put("displayName", frame.displayName)
                    put("lastKnownVersion", frame.lastKnownVersion)
                }
                is ClientFrame.DiscardToCrib -> {
                    put("seat", frame.seat)
                    put("cards", JSONArray(frame.cards))
                    put("expectedVersion", frame.expectedVersion)
                }
                is ClientFrame.PlayCard -> {
                    put("seat", frame.seat)
                    put("cardCode", frame.cardCode)
                    put("expectedVersion", frame.expectedVersion)
                }
                is ClientFrame.DeclareGo -> {
                    put("seat", frame.seat)
                    put("expectedVersion", frame.expectedVersion)
                }
                is ClientFrame.AckShow -> {
                    put("seat", frame.seat)
                    put("expectedVersion", frame.expectedVersion)
                }
                is ClientFrame.LeaveRoom -> {
                    put("seat", frame.seat)
                    put("playerName", frame.playerName)
                }
                is ClientFrame.Ping -> {
                    put("sentAtMs", frame.sentAtMs)
                }
            }
        }
        return json.toString()
    }

    fun decodeServerFrame(rawText: String): ServerFrame {
        return try {
            val json = JSONObject(rawText)
            when (json.optString("type")) {
                "STATE_SYNC", "ROOM_CREATED", "PLAYER_JOINED" -> {
                    val roomObj = json.optJSONObject("room") ?: json
                    ServerFrame.StateSync(decodeRoom(roomObj))
                }
                "TURN_REJECTED" -> {
                    val reason = json.optString("reason", "Move rejected by server.")
                    val latest = json.optJSONObject("room")?.let { decodeRoom(it) }
                    ServerFrame.TurnRejected(reason, latest)
                }
                "PLAYER_PRESENCE" -> {
                    ServerFrame.PlayerPresence(
                        uid = json.optString("uid", ""),
                        online = json.optBoolean("online", false)
                    )
                }
                "PONG" -> {
                    ServerFrame.Pong(sentAtMs = json.optLong("sentAtMs", 0L))
                }
                else -> {
                    ServerFrame.Error(
                        code = json.optString("code", "UNKNOWN_FRAME"),
                        message = json.optString("message", "Unrecognized server message.")
                    )
                }
            }
        } catch (e: Exception) {
            ServerFrame.Error(code = "DECODE_ERROR", message = e.message ?: "Malformed JSON frame.")
        }
    }

    fun encodeRoom(room: CribbageRoom): JSONObject = JSONObject().apply {
        put("roomCode", room.roomCode)
        put("hostUid", room.hostUid)
        put("hostName", room.hostName)
        put("guestUid", room.guestUid)
        put("guestName", room.guestName)
        put("memberUids", JSONArray(room.memberUids))
        put("status", room.status)
        put("targetScore", room.targetScore)
        put("hostScore", room.hostScore)
        put("hostBackPeg", room.hostBackPeg)
        put("guestScore", room.guestScore)
        put("guestBackPeg", room.guestBackPeg)
        put("winnerSeat", room.winnerSeat)
        put("lastActionSummary", room.lastActionSummary)
        put("stateVersion", room.stateVersion)
        put("round", JSONObject().apply {
            put("roundNumber", room.round.roundNumber)
            put("dealerSeat", room.round.dealerSeat)
            put("activeTurnSeat", room.round.activeTurnSeat)
            put("hostHand", JSONArray(room.round.hostHand))
            put("guestHand", JSONArray(room.round.guestHand))
            put("hostPlayedCards", JSONArray(room.round.hostPlayedCards))
            put("guestPlayedCards", JSONArray(room.round.guestPlayedCards))
            put("cribCards", JSONArray(room.round.cribCards))
            put("hostDiscarded", room.round.hostDiscarded)
            put("guestDiscarded", room.round.guestDiscarded)
            put("starterCard", room.round.starterCard)
            put("peggingPile", JSONArray(room.round.peggingPile))
            put("peggingCount", room.round.peggingCount)
            put("peggingHistory", JSONArray(room.round.peggingHistory))
            put("hostSaidGo", room.round.hostSaidGo)
            put("guestSaidGo", room.round.guestSaidGo)
            put("lastPlaySeat", room.round.lastPlaySeat)
            put("hostAckShow", room.round.hostAckShow)
            put("guestAckShow", room.round.guestAckShow)
        })
    }

    fun decodeRoom(json: JSONObject): CribbageRoom {
        val r = json.optJSONObject("round") ?: JSONObject()
        val round = RoundState(
            roundNumber = r.optInt("roundNumber", 1),
            dealerSeat = r.optInt("dealerSeat", 0),
            activeTurnSeat = r.optInt("activeTurnSeat", 1),
            hostHand = r.optJSONArray("hostHand").toStringList(),
            guestHand = r.optJSONArray("guestHand").toStringList(),
            hostPlayedCards = r.optJSONArray("hostPlayedCards").toStringList(),
            guestPlayedCards = r.optJSONArray("guestPlayedCards").toStringList(),
            cribCards = r.optJSONArray("cribCards").toStringList(),
            hostDiscarded = r.optBoolean("hostDiscarded", false),
            guestDiscarded = r.optBoolean("guestDiscarded", false),
            starterCard = r.optString("starterCard", ""),
            peggingPile = r.optJSONArray("peggingPile").toStringList(),
            peggingCount = r.optInt("peggingCount", 0),
            peggingHistory = r.optJSONArray("peggingHistory").toStringList(),
            hostSaidGo = r.optBoolean("hostSaidGo", false),
            guestSaidGo = r.optBoolean("guestSaidGo", false),
            lastPlaySeat = r.optInt("lastPlaySeat", -1),
            hostAckShow = r.optBoolean("hostAckShow", false),
            guestAckShow = r.optBoolean("guestAckShow", false)
        )
        return CribbageRoom(
            id = json.optString("roomCode", ""),
            roomCode = json.optString("roomCode", ""),
            hostUid = json.optString("hostUid", ""),
            hostName = json.optString("hostName", ""),
            guestUid = json.optString("guestUid", ""),
            guestName = json.optString("guestName", ""),
            memberUids = json.optJSONArray("memberUids").toStringList(),
            status = RoomStatus.safeValueOf(json.optString("status", RoomStatus.WAITING.name)).name,
            targetScore = json.optInt("targetScore", 121),
            hostScore = json.optInt("hostScore", 0),
            hostBackPeg = json.optInt("hostBackPeg", 0),
            guestScore = json.optInt("guestScore", 0),
            guestBackPeg = json.optInt("guestBackPeg", 0),
            winnerSeat = json.optInt("winnerSeat", -1),
            lastActionSummary = json.optString("lastActionSummary", ""),
            stateVersion = json.optInt("stateVersion", 0),
            round = round
        )
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return List(length()) { i -> optString(i, "") }.filter { it.isNotEmpty() }
    }
}

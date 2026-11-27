package com.example.model

import androidx.annotation.Keep
import com.example.game.Card
import com.example.game.CribbageScorer
import com.example.game.HandScoreBreakdown
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class RoomStatus {
    WAITING,
    DISCARD,
    PEGGING,
    SHOW,
    FINISHED,
    ABANDONED;

    companion object {
        fun safeValueOf(raw: String): RoomStatus =
            entries.firstOrNull { it.name == raw } ?: WAITING
    }
}

enum class MatchMode {
    MULTIPLAYER_CLOUD,
    MULTIPLAYER_WS,
    PRACTICE_BOT;

    companion object {
        fun safeValueOf(raw: String): MatchMode =
            entries.firstOrNull { it.name == raw } ?: MULTIPLAYER_CLOUD
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Player",
    val gamesPlayed: Int = 0,
    val gamesWon: Int = 0,
    val skunksGiven: Int = 0,
    val highestHandScore: Int = 0,
    val totalPointsPegged: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "displayName" to displayName.take(40).ifBlank { "Player" },
        "gamesPlayed" to gamesPlayed.coerceIn(0, 1_000_000),
        "gamesWon" to gamesWon.coerceIn(0, gamesPlayed.coerceAtLeast(0)),
        "skunksGiven" to skunksGiven.coerceIn(0, gamesWon.coerceAtLeast(0)),
        "highestHandScore" to highestHandScore.coerceIn(0, 29),
        "totalPointsPegged" to totalPointsPegged.coerceIn(0, 100_000_000),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class MatchRecord(
    @DocumentId val id: String = "",
    val opponentName: String = "",
    val matchMode: String = MatchMode.MULTIPLAYER_CLOUD.name,
    val myScore: Int = 0,
    val opponentScore: Int = 0,
    val won: Boolean = false,
    val skunk: Boolean = false,
    val highestHand: Int = 0,
    val roomCode: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "opponentName" to opponentName.take(40).ifBlank { "Opponent" },
        "matchMode" to MatchMode.safeValueOf(matchMode).name,
        "myScore" to myScore.coerceIn(0, 121),
        "opponentScore" to opponentScore.coerceIn(0, 121),
        "won" to won,
        "skunk" to skunk,
        "highestHand" to highestHand.coerceIn(0, 29),
        "roomCode" to roomCode.take(12),
        "createdAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class RoundState(
    val roundNumber: Int = 1,
    val dealerSeat: Int = 0,
    val activeTurnSeat: Int = 1,
    val hostHand: List<String> = emptyList(),
    val guestHand: List<String> = emptyList(),
    val hostPlayedCards: List<String> = emptyList(),
    val guestPlayedCards: List<String> = emptyList(),
    val cribCards: List<String> = emptyList(),
    val hostDiscarded: Boolean = false,
    val guestDiscarded: Boolean = false,
    val starterCard: String = "",
    val peggingPile: List<String> = emptyList(),
    val peggingCount: Int = 0,
    val peggingHistory: List<String> = emptyList(),
    val hostSaidGo: Boolean = false,
    val guestSaidGo: Boolean = false,
    val lastPlaySeat: Int = -1,
    val hostAckShow: Boolean = false,
    val guestAckShow: Boolean = false
) {
    fun toMap(): Map<String, Any> = mapOf(
        "roundNumber" to roundNumber.coerceIn(1, 100),
        "dealerSeat" to if (dealerSeat == 1) 1 else 0,
        "activeTurnSeat" to if (activeTurnSeat == 1) 1 else 0,
        "hostHand" to hostHand.take(6),
        "guestHand" to guestHand.take(6),
        "hostPlayedCards" to hostPlayedCards.take(4),
        "guestPlayedCards" to guestPlayedCards.take(4),
        "cribCards" to cribCards.take(4),
        "hostDiscarded" to hostDiscarded,
        "guestDiscarded" to guestDiscarded,
        "starterCard" to starterCard.take(4),
        "peggingPile" to peggingPile.take(8),
        "peggingCount" to peggingCount.coerceIn(0, 31),
        "peggingHistory" to peggingHistory.take(16),
        "hostSaidGo" to hostSaidGo,
        "guestSaidGo" to guestSaidGo,
        "lastPlaySeat" to lastPlaySeat.coerceIn(-1, 1),
        "hostAckShow" to hostAckShow,
        "guestAckShow" to guestAckShow
    )

    fun handForSeat(seat: Int): List<String> = if (seat == 0) hostHand else guestHand
    fun playedCardsForSeat(seat: Int): List<String> = if (seat == 0) hostPlayedCards else guestPlayedCards
    fun hasDiscarded(seat: Int): Boolean = if (seat == 0) hostDiscarded else guestDiscarded
    fun hasSaidGo(seat: Int): Boolean = if (seat == 0) hostSaidGo else guestSaidGo
    fun hasAckShow(seat: Int): Boolean = if (seat == 0) hostAckShow else guestAckShow
}

@Keep
@IgnoreExtraProperties
data class CribbageRoom(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val hostUid: String = "",
    val hostName: String = "",
    val guestUid: String = "",
    val guestName: String = "",
    val memberUids: List<String> = emptyList(),
    val status: String = RoomStatus.WAITING.name,
    val targetScore: Int = 121,
    val hostScore: Int = 0,
    val hostBackPeg: Int = 0,
    val guestScore: Int = 0,
    val guestBackPeg: Int = 0,
    val winnerSeat: Int = -1,
    val lastActionSummary: String = "",
    val stateVersion: Int = 0,
    val round: RoundState = RoundState(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: RoomStatus get() = RoomStatus.safeValueOf(status)

    fun seatForUid(uid: String): Int = when (uid) {
        hostUid -> 0
        guestUid -> 1
        else -> -1
    }

    fun playerName(seat: Int): String = if (seat == 0) {
        hostName.ifBlank { "Host" }
    } else {
        guestName.ifBlank { "Guest" }
    }

    fun scoreForSeat(seat: Int): Int = if (seat == 0) hostScore else guestScore
    fun backPegForSeat(seat: Int): Int = if (seat == 0) hostBackPeg else guestBackPeg

    fun toCreateMap(): Map<String, Any> = mapOf(
        "roomCode" to roomCode.uppercase().take(12),
        "hostUid" to hostUid,
        "hostName" to hostName.take(40).ifBlank { "Host" },
        "guestUid" to "",
        "guestName" to "",
        "memberUids" to listOf(hostUid),
        "status" to RoomStatus.WAITING.name,
        "targetScore" to if (targetScore == 61) 61 else 121,
        "hostScore" to 0,
        "hostBackPeg" to 0,
        "guestScore" to 0,
        "guestBackPeg" to 0,
        "winnerSeat" to -1,
        "lastActionSummary" to lastActionSummary.take(180),
        "stateVersion" to 0,
        "round" to round.toMap(),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toMoveUpdateMap(): Map<String, Any> = mapOf(
        "status" to parsedStatus.name,
        "hostScore" to hostScore.coerceIn(0, 121),
        "hostBackPeg" to hostBackPeg.coerceIn(0, 121),
        "guestScore" to guestScore.coerceIn(0, 121),
        "guestBackPeg" to guestBackPeg.coerceIn(0, 121),
        "winnerSeat" to winnerSeat.coerceIn(-1, 1),
        "round" to round.toMap(),
        "lastActionSummary" to lastActionSummary.take(180),
        "stateVersion" to stateVersion,
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

data class ShowBreakdownState(
    val starter: Card,
    val nonDealerSeat: Int,
    val dealerSeat: Int,
    val nonDealerCards: List<Card>,
    val nonDealerScore: HandScoreBreakdown,
    val dealerCards: List<Card>,
    val dealerScore: HandScoreBreakdown,
    val cribCards: List<Card>,
    val cribScore: HandScoreBreakdown
) {
    companion object {
        fun compute(room: CribbageRoom): ShowBreakdownState? {
            val starter = Card.parse(room.round.starterCard) ?: return null
            val dealer = room.round.dealerSeat
            val nonDealer = 1 - dealer
            val ndCards = Card.parseList(room.round.playedCardsForSeat(nonDealer))
            val dCards = Card.parseList(room.round.playedCardsForSeat(dealer))
            val crib = Card.parseList(room.round.cribCards)
            if (ndCards.size != 4 || dCards.size != 4 || crib.size != 4) return null
            return ShowBreakdownState(
                starter = starter,
                nonDealerSeat = nonDealer,
                dealerSeat = dealer,
                nonDealerCards = ndCards.sorted(),
                nonDealerScore = CribbageScorer.scoreHand(ndCards, starter, isCrib = false),
                dealerCards = dCards.sorted(),
                dealerScore = CribbageScorer.scoreHand(dCards, starter, isCrib = false),
                cribCards = crib.sorted(),
                cribScore = CribbageScorer.scoreHand(crib, starter, isCrib = true)
            )
        }
    }
}

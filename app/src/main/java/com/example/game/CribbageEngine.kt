package com.example.game

import com.example.model.CribbageRoom
import com.example.model.RoomStatus
import com.example.model.RoundState
import java.security.SecureRandom

/**
 * Pure deterministic Cribbage state-machine transitions.
 * Used identically across Firestore transactions, WebSocket room relays, and Solo Practice mode.
 */
object CribbageEngine {

    private val random = SecureRandom()
    private val roomAlphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    fun generateRoomCode(): String {
        return buildString(6) {
            repeat(6) {
                append(roomAlphabet[random.nextInt(roomAlphabet.length)])
            }
        }
    }

    /**
     * Deals 6 cards to each seat for a new hand and sets phase to DISCARD.
     */
    fun dealRound(
        room: CribbageRoom,
        roundNumber: Int,
        dealerSeat: Int,
        summary: String,
        incrementVersion: Boolean = true
    ): CribbageRoom {
        val deck = Card.shuffledDeck(random)
        val hostCards = deck.subList(0, 6).sorted().map { it.code }
        val guestCards = deck.subList(6, 12).sorted().map { it.code }
        val nextRound = RoundState(
            roundNumber = roundNumber,
            dealerSeat = dealerSeat,
            activeTurnSeat = 1 - dealerSeat,
            hostHand = hostCards,
            guestHand = guestCards,
            hostPlayedCards = emptyList(),
            guestPlayedCards = emptyList(),
            cribCards = emptyList(),
            hostDiscarded = false,
            guestDiscarded = false,
            starterCard = "",
            peggingPile = emptyList(),
            peggingCount = 0,
            peggingHistory = emptyList(),
            hostSaidGo = false,
            guestSaidGo = false,
            lastPlaySeat = -1,
            hostAckShow = false,
            guestAckShow = false
        )
        return room.copy(
            status = RoomStatus.DISCARD.name,
            lastActionSummary = summary.take(180),
            stateVersion = if (incrementVersion) room.stateVersion + 1 else room.stateVersion,
            round = nextRound
        )
    }

    /**
     * Applies a player's 2-card discard to the dealer's crib.
     * Once both players have discarded, cuts the starter card from the remaining 40-card deck,
     * awards His Heels (+2 to dealer) if a Jack is cut, and starts PEGGING with non-dealer leading.
     */
    fun applyDiscard(
        room: CribbageRoom,
        seat: Int,
        discardCodes: List<String>
    ): Result<CribbageRoom> {
        if (room.parsedStatus != RoomStatus.DISCARD) {
            return Result.failure(IllegalStateException("Not in discard phase."))
        }
        if (seat != 0 && seat != 1) {
            return Result.failure(IllegalArgumentException("Invalid player seat."))
        }
        if (room.round.hasDiscarded(seat)) {
            return Result.failure(IllegalStateException("You already discarded for this hand."))
        }
        val uniqueDiscards = discardCodes.distinct()
        if (uniqueDiscards.size != 2) {
            return Result.failure(IllegalArgumentException("Select exactly 2 cards for the crib."))
        }

        val currentHand = room.round.handForSeat(seat)
        if (!currentHand.containsAll(uniqueDiscards)) {
            return Result.failure(IllegalArgumentException("Selected cards are not in your hand."))
        }

        val remainingHand = currentHand.filterNot { it in uniqueDiscards }
        val updatedCrib = (room.round.cribCards + uniqueDiscards).take(4)

        var updatedRound = if (seat == 0) {
            room.round.copy(
                hostHand = remainingHand,
                hostDiscarded = true,
                cribCards = updatedCrib
            )
        } else {
            room.round.copy(
                guestHand = remainingHand,
                guestDiscarded = true,
                cribCards = updatedCrib
            )
        }

        val actorName = room.playerName(seat)
        if (!updatedRound.hostDiscarded || !updatedRound.guestDiscarded) {
            val waitingFor = room.playerName(1 - seat)
            return Result.success(
                room.copy(
                    round = updatedRound,
                    lastActionSummary = "$actorName sent 2 cards to the crib. Waiting for $waitingFor.",
                    stateVersion = room.stateVersion + 1
                )
            )
        }

        // Both players discarded -> cut starter card from remaining 40 cards
        val usedCodes = (updatedRound.hostHand + updatedRound.guestHand + updatedRound.cribCards).toSet()
        val remainingDeck = Card.fullDeck().filterNot { it.code in usedCodes }
        val starter = remainingDeck[random.nextInt(remainingDeck.size)]

        val nonDealer = 1 - updatedRound.dealerSeat
        updatedRound = updatedRound.copy(
            starterCard = starter.code,
            activeTurnSeat = nonDealer,
            peggingPile = emptyList(),
            peggingCount = 0,
            peggingHistory = emptyList(),
            hostSaidGo = false,
            guestSaidGo = false,
            lastPlaySeat = -1
        )

        var nextRoom = room.copy(
            status = RoomStatus.PEGGING.name,
            round = updatedRound,
            stateVersion = room.stateVersion + 1
        )

        // Check His Heels: starter card is a Jack -> Dealer immediately pegs 2 points
        if (starter.rank == Rank.JACK) {
            val dealerName = room.playerName(updatedRound.dealerSeat)
            nextRoom = awardPoints(
                room = nextRoom,
                seat = updatedRound.dealerSeat,
                points = 2,
                reason = "Cut ${starter.display} — His Heels! $dealerName pegs +2."
            )
        } else {
            val leaderName = room.playerName(nonDealer)
            nextRoom = nextRoom.copy(
                lastActionSummary = "Starter cut: ${starter.display}. $leaderName leads the pegging."
            )
        }

        return Result.success(nextRoom)
    }

    fun legalPeggingCards(handCodes: List<String>, currentCount: Int): List<Card> {
        return Card.parseList(handCodes).filter { currentCount + it.rank.pegValue <= 31 }
    }

    /**
     * Plays a card during the PEGGING phase, scores pegging points, checks win,
     * handles 31 resets, Go / Last Card, and transitions to SHOW when all 8 cards are played.
     */
    fun applyPlayCard(
        room: CribbageRoom,
        seat: Int,
        cardCode: String
    ): Result<CribbageRoom> {
        if (room.parsedStatus != RoomStatus.PEGGING) {
            return Result.failure(IllegalStateException("Not in pegging phase."))
        }
        if (room.round.activeTurnSeat != seat) {
            return Result.failure(IllegalStateException("Wait for your opponent's turn."))
        }
        val card = Card.parse(cardCode)
            ?: return Result.failure(IllegalArgumentException("Invalid card."))
        val handCodes = room.round.handForSeat(seat)
        if (card.code !in handCodes) {
            return Result.failure(IllegalArgumentException("Card is not in your hand."))
        }
        val newCount = room.round.peggingCount + card.rank.pegValue
        if (newCount > 31) {
            return Result.failure(IllegalArgumentException("Cannot exceed 31."))
        }

        val pileBefore = Card.parseList(room.round.peggingPile)
        val pegScore = CribbageScorer.scorePeggingPlay(pileBefore, card)

        val nextHand = handCodes.filterNot { it == card.code }
        val nextPlayed = room.round.playedCardsForSeat(seat) + card.code
        val nextPile = room.round.peggingPile + card.code
        val nextHistory = room.round.peggingHistory + "$seat:${card.code}"

        var nextRound = if (seat == 0) {
            room.round.copy(
                hostHand = nextHand,
                hostPlayedCards = nextPlayed,
                peggingPile = nextPile,
                peggingCount = newCount,
                peggingHistory = nextHistory,
                lastPlaySeat = seat
            )
        } else {
            room.round.copy(
                guestHand = nextHand,
                guestPlayedCards = nextPlayed,
                peggingPile = nextPile,
                peggingCount = newCount,
                peggingHistory = nextHistory,
                lastPlaySeat = seat
            )
        }

        val actorName = room.playerName(seat)
        val baseAction = if (pegScore.points > 0) {
            "$actorName played ${card.display} (count $newCount): ${pegScore.summary} (+${pegScore.points})"
        } else {
            "$actorName played ${card.display} (count $newCount)"
        }

        var nextRoom = room.copy(
            round = nextRound,
            stateVersion = room.stateVersion + 1
        )

        if (pegScore.points > 0) {
            nextRoom = awardPoints(nextRoom, seat, pegScore.points, baseAction)
            if (nextRoom.parsedStatus == RoomStatus.FINISHED) {
                return Result.success(nextRoom)
            }
        } else {
            nextRoom = nextRoom.copy(lastActionSummary = baseAction)
        }

        // Did BOTH players finish all 4 cards?
        val bothHandsEmpty = nextRoom.round.hostHand.isEmpty() && nextRoom.round.guestHand.isEmpty()
        if (bothHandsEmpty) {
            // Award Last Card (+1) unless this play already reached 31 (which gave +2)
            if (newCount < 31) {
                nextRoom = awardPoints(
                    nextRoom,
                    seat,
                    1,
                    "${nextRoom.lastActionSummary} • Last Card (+1)"
                )
                if (nextRoom.parsedStatus == RoomStatus.FINISHED) {
                    return Result.success(nextRoom)
                }
            }
            return Result.success(enterShowAndScore(nextRoom))
        }

        // If count reached exact 31, reset count to 0 and pass lead to opponent (if they have cards)
        if (newCount == 31) {
            val opponent = 1 - seat
            val nextLeader = if (nextRoom.round.handForSeat(opponent).isNotEmpty()) opponent else seat
            nextRoom = nextRoom.copy(
                round = nextRoom.round.copy(
                    peggingPile = emptyList(),
                    peggingCount = 0,
                    hostSaidGo = false,
                    guestSaidGo = false,
                    lastPlaySeat = -1,
                    activeTurnSeat = nextLeader
                )
            )
            return Result.success(nextRoom)
        }

        // Determine next active turn seat
        val opponent = 1 - seat
        val opponentCanPlay = legalPeggingCards(nextRoom.round.handForSeat(opponent), newCount).isNotEmpty()
        val actorCanPlay = legalPeggingCards(nextRoom.round.handForSeat(seat), newCount).isNotEmpty()

        nextRoom = when {
            opponentCanPlay && !nextRoom.round.hasSaidGo(opponent) -> {
                nextRoom.copy(round = nextRoom.round.copy(activeTurnSeat = opponent))
            }
            nextRoom.round.hasSaidGo(opponent) && actorCanPlay -> {
                // Opponent already said Go; current player continues playing under 31
                nextRoom.copy(round = nextRoom.round.copy(activeTurnSeat = seat))
            }
            nextRoom.round.hasSaidGo(opponent) && !actorCanPlay -> {
                // Both stuck -> award +1 for Go to last player (seat) and reset count!
                val awarded = awardPoints(
                    nextRoom,
                    seat,
                    1,
                    "${nextRoom.lastActionSummary} • Go (+1 to $actorName)"
                )
                if (awarded.parsedStatus == RoomStatus.FINISHED) {
                    awarded
                } else {
                    val nextLeader = if (awarded.round.handForSeat(opponent).isNotEmpty()) opponent else seat
                    awarded.copy(
                        round = awarded.round.copy(
                            peggingPile = emptyList(),
                            peggingCount = 0,
                            hostSaidGo = false,
                            guestSaidGo = false,
                            lastPlaySeat = -1,
                            activeTurnSeat = nextLeader
                        )
                    )
                }
            }
            else -> {
                // Opponent has no legal play yet -> pass turn to opponent so they can declare Go (or auto-resolve if opponent has 0 cards)
                if (nextRoom.round.handForSeat(opponent).isEmpty()) {
                    if (actorCanPlay) {
                        val roundWithOppGo = if (opponent == 0) {
                            nextRoom.round.copy(hostSaidGo = true, activeTurnSeat = seat)
                        } else {
                            nextRoom.round.copy(guestSaidGo = true, activeTurnSeat = seat)
                        }
                        nextRoom.copy(round = roundWithOppGo)
                    } else {
                        val awarded = awardPoints(
                            nextRoom,
                            seat,
                            1,
                            "${nextRoom.lastActionSummary} • Go (+1 to $actorName)"
                        )
                        if (awarded.parsedStatus == RoomStatus.FINISHED) {
                            awarded
                        } else {
                            awarded.copy(
                                round = awarded.round.copy(
                                    peggingPile = emptyList(),
                                    peggingCount = 0,
                                    hostSaidGo = false,
                                    guestSaidGo = false,
                                    lastPlaySeat = -1,
                                    activeTurnSeat = seat
                                )
                            )
                        }
                    }
                } else {
                    nextRoom.copy(round = nextRoom.round.copy(activeTurnSeat = opponent))
                }
            }
        }

        return Result.success(nextRoom)
    }

    /**
     * Player declares "Go" because no remaining card in their hand can be played without exceeding 31.
     */
    fun applyDeclareGo(room: CribbageRoom, seat: Int): Result<CribbageRoom> {
        if (room.parsedStatus != RoomStatus.PEGGING) {
            return Result.failure(IllegalStateException("Not in pegging phase."))
        }
        if (room.round.activeTurnSeat != seat) {
            return Result.failure(IllegalStateException("Wait for your turn to declare Go."))
        }
        val legal = legalPeggingCards(room.round.handForSeat(seat), room.round.peggingCount)
        if (legal.isNotEmpty()) {
            return Result.failure(IllegalStateException("You have a playable card under 31."))
        }

        val actorName = room.playerName(seat)
        val opponent = 1 - seat
        val oppCanPlay = legalPeggingCards(room.round.handForSeat(opponent), room.round.peggingCount).isNotEmpty()

        val updatedRound = if (seat == 0) {
            room.round.copy(hostSaidGo = true)
        } else {
            room.round.copy(guestSaidGo = true)
        }

        if (oppCanPlay) {
            // Opponent can still play more cards under 31
            return Result.success(
                room.copy(
                    round = updatedRound.copy(activeTurnSeat = opponent),
                    lastActionSummary = "$actorName says \"Go!\" — ${room.playerName(opponent)} to play.",
                    stateVersion = room.stateVersion + 1
                )
            )
        }

        // Neither player can play -> award +1 for Go to lastPlaySeat and reset count to 0
        val scorerSeat = if (room.round.lastPlaySeat in 0..1) room.round.lastPlaySeat else opponent
        val scorerName = room.playerName(scorerSeat)
        var nextRoom = room.copy(
            round = updatedRound,
            stateVersion = room.stateVersion + 1
        )
        nextRoom = awardPoints(
            nextRoom,
            scorerSeat,
            1,
            "$actorName says \"Go!\" — $scorerName pegs +1 for Go."
        )
        if (nextRoom.parsedStatus == RoomStatus.FINISHED) {
            return Result.success(nextRoom)
        }

        // Next lead goes to the player who did NOT play the last card (if they have cards left)
        val preferredLeader = 1 - scorerSeat
        val nextLeader = if (nextRoom.round.handForSeat(preferredLeader).isNotEmpty()) {
            preferredLeader
        } else {
            scorerSeat
        }

        return Result.success(
            nextRoom.copy(
                round = nextRoom.round.copy(
                    peggingPile = emptyList(),
                    peggingCount = 0,
                    hostSaidGo = false,
                    guestSaidGo = false,
                    lastPlaySeat = -1,
                    activeTurnSeat = nextLeader
                )
            )
        )
    }

    /**
     * Scores the Show in official Cribbage order:
     * 1) Non-Dealer's Hand (first peg-out wins immediately!)
     * 2) Dealer's Hand
     * 3) Dealer's Crib
     */
    private fun enterShowAndScore(room: CribbageRoom): CribbageRoom {
        val starter = Card.parse(room.round.starterCard) ?: return room
        val dealer = room.round.dealerSeat
        val nonDealer = 1 - dealer

        val ndHand = Card.parseList(room.round.playedCardsForSeat(nonDealer))
        val dHand = Card.parseList(room.round.playedCardsForSeat(dealer))
        val crib = Card.parseList(room.round.cribCards)

        val ndPts = CribbageScorer.scoreHand(ndHand, starter, isCrib = false).totalPoints
        val dPts = CribbageScorer.scoreHand(dHand, starter, isCrib = false).totalPoints
        val cribPts = CribbageScorer.scoreHand(crib, starter, isCrib = true).totalPoints

        var next = room.copy(
            status = RoomStatus.SHOW.name,
            round = room.round.copy(
                peggingPile = emptyList(),
                peggingCount = 0,
                hostSaidGo = false,
                guestSaidGo = false,
                hostAckShow = false,
                guestAckShow = false
            )
        )

        // 1. Non-Dealer counts first!
        if (ndPts > 0) {
            next = awardPoints(
                next,
                nonDealer,
                ndPts,
                "${room.playerName(nonDealer)} counted $ndPts in Show and pegged out!"
            )
            if (next.parsedStatus == RoomStatus.FINISHED) return next
        }

        // 2. Dealer's Hand counts second
        if (dPts > 0) {
            next = awardPoints(
                next,
                dealer,
                dPts,
                "${room.playerName(dealer)} counted $dPts in Hand and pegged out!"
            )
            if (next.parsedStatus == RoomStatus.FINISHED) return next
        }

        // 3. Dealer's Crib counts third
        if (cribPts > 0) {
            next = awardPoints(
                next,
                dealer,
                cribPts,
                "${room.playerName(dealer)} counted $cribPts in the Crib and pegged out!"
            )
            if (next.parsedStatus == RoomStatus.FINISHED) return next
        }

        val summary = "Show: ${room.playerName(nonDealer)} +$ndPts • ${room.playerName(dealer)} +$dPts (Hand) +$cribPts (Crib)"
        return next.copy(lastActionSummary = summary.take(180))
    }

    /**
     * Acknowledges the Show breakdown. Once both players acknowledge (or immediately in Solo Practice),
     * swaps the dealer and deals the next hand.
     */
    fun applyAcknowledgeShow(
        room: CribbageRoom,
        seat: Int,
        autoAckOpponent: Boolean = false
    ): Result<CribbageRoom> {
        if (room.parsedStatus != RoomStatus.SHOW) {
            return Result.failure(IllegalStateException("Not in Show phase."))
        }
        val updatedRound = when {
            autoAckOpponent -> room.round.copy(hostAckShow = true, guestAckShow = true)
            seat == 0 -> room.round.copy(hostAckShow = true)
            else -> room.round.copy(guestAckShow = true)
        }

        if (!updatedRound.hostAckShow || !updatedRound.guestAckShow) {
            return Result.success(
                room.copy(
                    round = updatedRound,
                    lastActionSummary = "${room.playerName(seat)} is ready for the next deal.",
                    stateVersion = room.stateVersion + 1
                )
            )
        }

        val nextDealer = 1 - room.round.dealerSeat
        val nextRoundNumber = (room.round.roundNumber + 1).coerceAtMost(100)
        return Result.success(
            dealRound(
                room = room,
                roundNumber = nextRoundNumber,
                dealerSeat = nextDealer,
                summary = "Hand #$nextRoundNumber dealt! ${room.playerName(nextDealer)} holds the Crib.",
                incrementVersion = true
            )
        )
    }

    private fun awardPoints(
        room: CribbageRoom,
        seat: Int,
        points: Int,
        reason: String
    ): CribbageRoom {
        if (points <= 0) return room.copy(lastActionSummary = reason.take(180))
        val target = room.targetScore
        return if (seat == 0) {
            val prevFront = room.hostScore
            val newFront = (prevFront + points).coerceAtMost(target)
            val won = newFront >= target
            room.copy(
                hostBackPeg = prevFront,
                hostScore = newFront,
                status = if (won) RoomStatus.FINISHED.name else room.status,
                winnerSeat = if (won) 0 else room.winnerSeat,
                lastActionSummary = if (won) {
                    "${room.playerName(0)} wins ${newFront}–${room.guestScore}! ($reason)".take(180)
                } else {
                    reason.take(180)
                }
            )
        } else {
            val prevFront = room.guestScore
            val newFront = (prevFront + points).coerceAtMost(target)
            val won = newFront >= target
            room.copy(
                guestBackPeg = prevFront,
                guestScore = newFront,
                status = if (won) RoomStatus.FINISHED.name else room.status,
                winnerSeat = if (won) 1 else room.winnerSeat,
                lastActionSummary = if (won) {
                    "${room.playerName(1)} wins ${newFront}–${room.hostScore}! ($reason)".take(180)
                } else {
                    reason.take(180)
                }
            )
        }
    }
}

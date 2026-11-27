package com.example

import com.example.game.Card
import com.example.game.CribbageBot
import com.example.game.CribbageEngine
import com.example.game.CribbageScorer
import com.example.model.CribbageRoom
import com.example.model.RoomStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CribbageScorerTest {

    @Test
    fun legendaryTwentyNineHandScoresExactly29() {
        val hand = Card.parseList(listOf("5S", "5C", "5D", "JH"))
        val starter = Card.parse("5H")!!
        val result = CribbageScorer.scoreHand(hand, starter, isCrib = false)
        assertEquals(29, result.totalPoints)
    }

    @Test
    fun flushScoresFourInHandAndZeroInCribUnlessFiveMatch() {
        val hand = Card.parseList(listOf("2H", "4H", "7H", "KH"))
        val offSuitStarter = Card.parse("9S")!!
        val matchingStarter = Card.parse("9H")!!

        val handFlush = CribbageScorer.scoreHand(hand, offSuitStarter, isCrib = false)
        val cribNoFlush = CribbageScorer.scoreHand(hand, offSuitStarter, isCrib = true)
        val cribFullFlush = CribbageScorer.scoreHand(hand, matchingStarter, isCrib = true)

        assertEquals(handFlush.totalPoints - 4, cribNoFlush.totalPoints)
        assertEquals(cribNoFlush.totalPoints + 5, cribFullFlush.totalPoints)
    }

    @Test
    fun doubleRunOfThreeWithFifteensScoresSixteen() {
        val hand = Card.parseList(listOf("6S", "7H", "8C", "7D"))
        val starter = Card.parse("2S")!!
        val result = CribbageScorer.scoreHand(hand, starter, isCrib = false)
        // Double run 6-7-8 (6) + Pair of 7s (2) + 7+8=15 x2 (4) + 6+7+2=15 x2 (4) = 16
        assertEquals(16, result.totalPoints)
    }

    @Test
    fun peggingScoresUnorderedRunsPairsAndThirtyOne() {
        val pile = Card.parseList(listOf("4S", "6H"))
        val play5 = CribbageScorer.scorePeggingPlay(pile, Card.parse("5D")!!)
        // Count = 15 (+2) + Run of 3 (4-5-6, +3) = 5 pts
        assertEquals(5, play5.points)

        val pileFor31 = Card.parseList(listOf("10S", "JH", "AD"))
        val playKing = CribbageScorer.scorePeggingPlay(pileFor31, Card.parse("KC")!!)
        assertEquals(2, playKing.points)
    }

    @Test
    fun engineDiscardCutPeggingAndBotFlowWorks() {
        val room = CribbageRoom(
            id = "TEST01",
            roomCode = "TEST01",
            hostUid = "u1",
            hostName = "Alice",
            guestUid = "u2",
            guestName = "Bob",
            memberUids = listOf("u1", "u2"),
            status = RoomStatus.WAITING.name,
            targetScore = 121
        )
        val dealt = CribbageEngine.dealRound(room, roundNumber = 1, dealerSeat = 0, summary = "Dealt")
        assertEquals(6, dealt.round.hostHand.size)
        assertEquals(6, dealt.round.guestHand.size)

        val hostDiscards = CribbageBot.chooseDiscards(dealt.round.hostHand, botIsDealer = true)
        assertEquals(2, hostDiscards.size)

        val afterHost = CribbageEngine.applyDiscard(dealt, 0, hostDiscards).getOrThrow()
        assertEquals(RoomStatus.DISCARD, afterHost.parsedStatus)

        val guestDiscards = CribbageBot.chooseDiscards(afterHost.round.guestHand, botIsDealer = false)
        val afterGuest = CribbageEngine.applyDiscard(afterHost, 1, guestDiscards).getOrThrow()
        assertEquals(RoomStatus.PEGGING, afterGuest.parsedStatus)
        assertEquals(4, afterGuest.round.cribCards.size)
        assertTrue(afterGuest.round.starterCard.isNotEmpty())
        assertEquals(1, afterGuest.round.activeTurnSeat)

        val leadCard = CribbageBot.choosePeggingCard(afterGuest, 1)
        assertNotNull(leadCard)
        val afterLead = CribbageEngine.applyPlayCard(afterGuest, 1, leadCard!!.code).getOrThrow()
        assertEquals(1, afterLead.round.peggingPile.size)
        assertEquals(0, afterLead.round.activeTurnSeat)
    }
}

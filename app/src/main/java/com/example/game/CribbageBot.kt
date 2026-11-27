package com.example.game

import com.example.model.CribbageRoom

/**
 * Deterministic parlor Cribbage bot for Solo Practice mode.
 * Evaluates all 15 possible 4-card keeps during Discard and selects optimal pegging plays.
 */
object CribbageBot {

    fun chooseDiscards(handCodes: List<String>, botIsDealer: Boolean): List<String> {
        val cards = Card.parseList(handCodes)
        if (cards.size <= 2) return handCodes

        var bestScore = Double.NEGATIVE_INFINITY
        var bestDiscards = listOf(cards[0].code, cards[1].code)

        // Check all 15 pairs of discards (6 choose 2)
        for (i in 0 until cards.size) {
            for (j in i + 1 until cards.size) {
                val discarded = listOf(cards[i], cards[j])
                val kept = cards.filterIndexed { idx, _ -> idx != i && idx != j }
                if (kept.size != 4) continue

                // Score the 4 kept cards using average over a representative sample of starter ranks
                val baseHandScore = evaluateKeptHand(kept)
                val cribHeuristic = evaluateCribPair(discarded[0], discarded[1])
                val totalEval = baseHandScore + if (botIsDealer) cribHeuristic else -cribHeuristic

                if (totalEval > bestScore) {
                    bestScore = totalEval
                    bestDiscards = listOf(discarded[0].code, discarded[1].code)
                }
            }
        }
        return bestDiscards
    }

    fun choosePeggingCard(room: CribbageRoom, botSeat: Int): Card? {
        val legal = CribbageEngine.legalPeggingCards(
            room.round.handForSeat(botSeat),
            room.round.peggingCount
        )
        if (legal.isEmpty()) return null
        val pile = Card.parseList(room.round.peggingPile)

        return legal.maxByOrNull { candidate ->
            val pegPts = CribbageScorer.scorePeggingPlay(pile, candidate).points
            val newCount = room.round.peggingCount + candidate.rank.pegValue
            var heuristic = pegPts * 10.0

            // Avoid leaving count at 5 or 21 where opponent can drop a 10-card for 15 or 31
            if (newCount == 5 || newCount == 21) heuristic -= 3.5
            // Prefer leading with low non-5 cards when count is 0
            if (room.round.peggingCount == 0 && candidate.rank == Rank.FIVE) heuristic -= 4.0
            if (room.round.peggingCount == 0 && candidate.rank.order <= 4) heuristic += 1.5
            // Slightly prefer higher cards when getting close to 31
            if (newCount in 26..30) heuristic += 1.0
            heuristic
        }
    }

    private fun evaluateKeptHand(kept: List<Card>): Double {
        // Compute exact hand points without starter + light bonus for 5-friendly / flush potential
        var score = 0.0
        val n = kept.size
        for (mask in 1 until (1 shl n)) {
            var sum = 0
            for (k in 0 until n) {
                if ((mask and (1 shl k)) != 0) sum += kept[k].rank.pegValue
            }
            if (sum == 15) score += 2.0
        }
        val byRank = kept.groupBy { it.rank }
        for ((_, group) in byRank) {
            score += when (group.size) {
                2 -> 2.0
                3 -> 6.0
                4 -> 12.0
                else -> 0.0
            }
        }
        val sortedRanks = byRank.keys.sortedBy { it.order }
        var idx = 0
        while (idx < sortedRanks.size) {
            var end = idx
            while (end + 1 < sortedRanks.size &&
                sortedRanks[end + 1].order == sortedRanks[end].order + 1
            ) {
                end++
            }
            val len = end - idx + 1
            if (len >= 3) {
                var mult = 1
                for (r in idx..end) mult *= byRank[sortedRanks[r]]?.size ?: 1
                score += len * mult
            }
            idx = end + 1
        }
        if (kept.all { it.suit == kept[0].suit }) score += 4.0
        if (kept.any { it.rank == Rank.FIVE }) score += 0.8
        return score
    }

    private fun evaluateCribPair(a: Card, b: Card): Double {
        var bonus = 0.0
        if (a.rank.pegValue + b.rank.pegValue == 15) bonus += 2.2
        if (a.rank == b.rank) bonus += 2.0
        if (a.rank == Rank.FIVE || b.rank == Rank.FIVE) bonus += 1.6
        if (kotlin.math.abs(a.rank.order - b.rank.order) == 1) bonus += 1.0
        if (a.suit == b.suit) bonus += 0.5
        return bonus
    }
}

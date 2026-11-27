package com.example.game

data class ScoreDetail(
    val category: String,
    val description: String,
    val points: Int
)

data class HandScoreBreakdown(
    val totalPoints: Int,
    val details: List<ScoreDetail>
)

data class PeggingScoreResult(
    val points: Int,
    val reasons: List<String>
) {
    val summary: String
        get() = if (reasons.isEmpty()) "" else reasons.joinToString(" + ")
}

/**
 * Authoritative 2-player Cribbage scoring engine covering:
 * - Hand & Crib scoring (15s, Pairs/Trips/Quads, Runs with multiplicity, 4/5-card Flushes, His Nobs)
 * - Pegging play scoring (15, 31, consecutive Pairs/Trips/Quads, unordered trailing Runs of 3..7)
 */
object CribbageScorer {

    fun scoreHand(hand: List<Card>, starter: Card, isCrib: Boolean): HandScoreBreakdown {
        if (hand.size != 4) return HandScoreBreakdown(0, emptyList())
        val allFive = hand + starter
        val details = mutableListOf<ScoreDetail>()

        // 1. Fifteens: enumerate all 31 non-empty subsets of the 5 cards
        var fifteenCount = 0
        val n = allFive.size
        for (mask in 1 until (1 shl n)) {
            var sum = 0
            val combo = mutableListOf<Card>()
            for (i in 0 until n) {
                if ((mask and (1 shl i)) != 0) {
                    sum += allFive[i].rank.pegValue
                    combo.add(allFive[i])
                }
            }
            if (sum == 15) {
                fifteenCount++
                details.add(
                    ScoreDetail(
                        category = "Fifteen",
                        description = combo.joinToString(" + ") { it.display },
                        points = 2
                    )
                )
            }
        }

        // 2. Pairs, Three-of-a-Kind (Pair Royal), Four-of-a-Kind (Double Pair Royal)
        val byRank = allFive.groupBy { it.rank }
        for ((rank, cards) in byRank.entries.sortedBy { it.key.order }) {
            when (cards.size) {
                2 -> details.add(
                    ScoreDetail(
                        category = "Pair",
                        description = "Pair of ${rank.shortLabel}s",
                        points = 2
                    )
                )
                3 -> details.add(
                    ScoreDetail(
                        category = "Pair Royal",
                        description = "Three ${rank.shortLabel}s",
                        points = 6
                    )
                )
                4 -> details.add(
                    ScoreDetail(
                        category = "Double Pair Royal",
                        description = "Four ${rank.shortLabel}s",
                        points = 12
                    )
                )
            }
        }

        // 3. Runs (longest contiguous rank sequence of length >= 3, multiplied by rank frequencies)
        val sortedUniqueRanks = byRank.keys.sortedBy { it.order }
        var idx = 0
        while (idx < sortedUniqueRanks.size) {
            var end = idx
            while (end + 1 < sortedUniqueRanks.size &&
                sortedUniqueRanks[end + 1].order == sortedUniqueRanks[end].order + 1
            ) {
                end++
            }
            val runLen = end - idx + 1
            if (runLen >= 3) {
                var multiplicity = 1
                val runRanks = mutableListOf<Rank>()
                for (rIdx in idx..end) {
                    val r = sortedUniqueRanks[rIdx]
                    runRanks.add(r)
                    multiplicity *= byRank[r]?.size ?: 1
                }
                val pts = runLen * multiplicity
                val label = when {
                    multiplicity == 1 -> "Run of $runLen"
                    multiplicity == 2 -> "Double Run of $runLen"
                    multiplicity == 3 -> "Triple Run of $runLen"
                    else -> "${multiplicity}x Run of $runLen"
                }
                details.add(
                    ScoreDetail(
                        category = label,
                        description = runRanks.joinToString("-") { it.shortLabel },
                        points = pts
                    )
                )
            }
            idx = end + 1
        }

        // 4. Flush (hand: 4 matching suits = 4 pts, +1 if starter matches; crib: all 5 must match)
        val handSuit = hand.first().suit
        val allHandSameSuit = hand.all { it.suit == handSuit }
        if (allHandSameSuit) {
            if (starter.suit == handSuit) {
                details.add(
                    ScoreDetail(
                        category = "Flush",
                        description = "Five ${handSuit.label} ${handSuit.symbol}",
                        points = 5
                    )
                )
            } else if (!isCrib) {
                details.add(
                    ScoreDetail(
                        category = "Flush",
                        description = "Four ${handSuit.label} ${handSuit.symbol}",
                        points = 4
                    )
                )
            }
        }

        // 5. His Nobs (Jack in hand matching starter's suit)
        val nobsJack = hand.firstOrNull { it.rank == Rank.JACK && it.suit == starter.suit }
        if (nobsJack != null) {
            details.add(
                ScoreDetail(
                    category = "His Nobs",
                    description = "${nobsJack.display} matches ${starter.suit.symbol}",
                    points = 1
                )
            )
        }

        return HandScoreBreakdown(
            totalPoints = details.sumOf { it.points },
            details = details
        )
    }

    /**
     * Scores a card newly added to the current pegging pile (where [pileBeforePlay] does NOT yet contain [playedCard]).
     */
    fun scorePeggingPlay(pileBeforePlay: List<Card>, playedCard: Card): PeggingScoreResult {
        val pile = pileBeforePlay + playedCard
        val newCount = pile.sumOf { it.rank.pegValue }
        var total = 0
        val reasons = mutableListOf<String>()

        // Fifteen / Thirty-One
        if (newCount == 15) {
            total += 2
            reasons.add("Fifteen for 2")
        } else if (newCount == 31) {
            total += 2
            reasons.add("Thirty-One for 2")
        }

        // Consecutive matching ranks from the end of the pile
        var sameRankCount = 1
        for (i in pile.size - 2 downTo 0) {
            if (pile[i].rank == playedCard.rank) {
                sameRankCount++
            } else {
                break
            }
        }
        when (sameRankCount) {
            2 -> {
                total += 2
                reasons.add("Pair for 2")
            }
            3 -> {
                total += 6
                reasons.add("Three of a Kind for 6")
            }
            4 -> {
                total += 12
                reasons.add("Four of a Kind for 12")
            }
        }

        // Longest trailing run of length >= 3 (in any play order, no duplicate ranks inside the window)
        var bestRun = 0
        for (len in pile.size downTo 3) {
            val window = pile.subList(pile.size - len, pile.size)
            val orders = window.map { it.rank.order }.sorted()
            var contiguous = true
            for (j in 1 until orders.size) {
                if (orders[j] != orders[j - 1] + 1) {
                    contiguous = false
                    break
                }
            }
            if (contiguous) {
                bestRun = len
                break
            }
        }
        if (bestRun >= 3) {
            total += bestRun
            reasons.add("Run of $bestRun for $bestRun")
        }

        return PeggingScoreResult(points = total, reasons = reasons)
    }
}

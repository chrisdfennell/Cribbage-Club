package com.example.game

import java.security.SecureRandom

enum class Suit(
    val code: Char,
    val symbol: String,
    val isRed: Boolean,
    val label: String
) {
    SPADES('S', "♠", false, "Spades"),
    HEARTS('H', "♥", true, "Hearts"),
    DIAMONDS('D', "♦", true, "Diamonds"),
    CLUBS('C', "♣", false, "Clubs");

    companion object {
        fun fromCode(ch: Char): Suit? = entries.firstOrNull { it.code == ch.uppercaseChar() }
    }
}

enum class Rank(
    val order: Int,
    val pegValue: Int,
    val shortLabel: String,
    val fullName: String
) {
    ACE(1, 1, "A", "Ace"),
    TWO(2, 2, "2", "Two"),
    THREE(3, 3, "3", "Three"),
    FOUR(4, 4, "4", "Four"),
    FIVE(5, 5, "5", "Five"),
    SIX(6, 6, "6", "Six"),
    SEVEN(7, 7, "7", "Seven"),
    EIGHT(8, 8, "8", "Eight"),
    NINE(9, 9, "9", "Nine"),
    TEN(10, 10, "10", "Ten"),
    JACK(11, 10, "J", "Jack"),
    QUEEN(12, 10, "Q", "Queen"),
    KING(13, 10, "K", "King");

    companion object {
        fun fromLabel(raw: String): Rank? = entries.firstOrNull { it.shortLabel == raw.uppercase() }
    }
}

data class Card(
    val rank: Rank,
    val suit: Suit
) : Comparable<Card> {

    val code: String get() = "${rank.shortLabel}${suit.code}"
    val display: String get() = "${rank.shortLabel}${suit.symbol}"
    val contentDescription: String get() = "${rank.fullName} of ${suit.label}"

    override fun compareTo(other: Card): Int {
        val rankCmp = rank.order.compareTo(other.rank.order)
        return if (rankCmp != 0) rankCmp else suit.ordinal.compareTo(other.suit.ordinal)
    }

    companion object {
        fun parse(code: String): Card? {
            val trimmed = code.trim().uppercase()
            if (trimmed.length < 2 || trimmed.length > 3) return null
            val suit = Suit.fromCode(trimmed.last()) ?: return null
            val rank = Rank.fromLabel(trimmed.dropLast(1)) ?: return null
            return Card(rank, suit)
        }

        fun parseList(codes: List<String>): List<Card> = codes.mapNotNull { parse(it) }

        fun fullDeck(): List<Card> = Suit.entries.flatMap { suit ->
            Rank.entries.map { rank -> Card(rank, suit) }
        }

        fun shuffledDeck(random: java.util.Random = SecureRandom()): List<Card> {
            return fullDeck().shuffled(random)
        }
    }
}

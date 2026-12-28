package com.anoxymoron.tuples.core

enum class CardShape {
    OVAL,
    DIAMOND,
    SQUIGGLE,
}

enum class CardColor {
    RED,
    GREEN,
    PURPLE,
}

enum class CardShading {
    SOLID,
    STRIPED,
    OPEN,
}

enum class CardCount(val value: Int) {
    ONE(1),
    TWO(2),
    THREE(3),
}

data class Card(
    val id: Int,
    val shape: CardShape,
    val color: CardColor,
    val shading: CardShading,
    val count: CardCount,
)

object SetDeck {
    const val STANDARD_DECK_SIZE = 81
    const val STANDARD_BOARD_SIZE = 12

    fun fullDeck(): List<Card> {
        val cards = ArrayList<Card>(STANDARD_DECK_SIZE)
        var id = 0
        for (shape in CardShape.entries) {
            for (color in CardColor.entries) {
                for (shading in CardShading.entries) {
                    for (count in CardCount.entries) {
                        cards.add(
                            Card(
                                id = id++,
                                shape = shape,
                                color = color,
                                shading = shading,
                                count = count,
                            )
                        )
                    }
                }
            }
        }
        return cards
    }

    /**
     * Three distinct cards form a valid Set iff for every attribute,
     * all three values are identical or all three are distinct.
     * Since each attribute has 3 ordinal values (0, 1, 2), this holds iff
     * (a + b + c) % 3 == 0.
     */
    fun isValidSet(a: Card, b: Card, c: Card): Boolean {
        if (a.id == b.id || a.id == c.id || b.id == c.id) return false
        return (a.shape.ordinal + b.shape.ordinal + c.shape.ordinal) % 3 == 0 &&
            (a.color.ordinal + b.color.ordinal + c.color.ordinal) % 3 == 0 &&
            (a.shading.ordinal + b.shading.ordinal + c.shading.ordinal) % 3 == 0 &&
            (a.count.ordinal + b.count.ordinal + c.count.ordinal) % 3 == 0
    }

    fun findFirstSet(cards: List<Card>): List<Int>? {
        val n = cards.size
        for (i in 0 until n - 2) {
            val a = cards[i]
            for (j in i + 1 until n - 1) {
                val b = cards[j]
                for (k in j + 1 until n) {
                    val c = cards[k]
                    if (isValidSet(a, b, c)) {
                        return listOf(a.id, b.id, c.id)
                    }
                }
            }
        }
        return null
    }

    fun hasValidSet(cards: List<Card>): Boolean = findFirstSet(cards) != null

    fun countValidSets(cards: List<Card>): Int {
        var count = 0
        val n = cards.size
        for (i in 0 until n - 2) {
            val a = cards[i]
            for (j in i + 1 until n - 1) {
                val b = cards[j]
                for (k in j + 1 until n) {
                    if (isValidSet(a, b, cards[k])) {
                        count++
                    }
                }
            }
        }
        return count
    }
}

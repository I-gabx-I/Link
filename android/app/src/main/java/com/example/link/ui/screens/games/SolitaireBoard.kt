package com.example.link.ui.screens.games

import kotlin.random.Random

internal data class SolitaireBoard(
    val stock: List<Int>,
    val waste: List<Int>,
    val hidden: List<Int>,
    val foundations: List<Int>,
    val columns: List<List<Int>>,
)

internal sealed interface SolitaireSource {
    data object Waste : SolitaireSource
    data class Column(val number: Int, val index: Int) : SolitaireSource
    data class Foundation(val suit: Int) : SolitaireSource
}

internal fun cardSuit(card: Int) = card / 13
internal fun cardRank(card: Int) = card % 13
internal fun redCard(card: Int) = cardSuit(card) % 2 == 1

internal fun newSolitaire(random: Random = Random.Default): SolitaireBoard {
    val deck = (0..51).shuffled(random)
    var dealt = 0
    val columns = List(7) { index -> deck.subList(dealt, dealt + index + 1).toList().also { dealt += it.size } }
    return SolitaireBoard(deck.drop(dealt), emptyList(), (0..6).toList(), List(4) { -1 }, columns)
}

internal fun drawSolitaire(board: SolitaireBoard): SolitaireBoard = when {
    board.stock.isNotEmpty() -> board.copy(stock = board.stock.dropLast(1), waste = board.waste + board.stock.last())
    board.waste.isNotEmpty() -> board.copy(stock = board.waste.reversed(), waste = emptyList())
    else -> board
}

internal fun sourceCards(board: SolitaireBoard, source: SolitaireSource): List<Int> = when (source) {
    SolitaireSource.Waste -> listOfNotNull(board.waste.lastOrNull())
    is SolitaireSource.Foundation -> listOfNotNull(board.foundations.getOrNull(source.suit)?.takeIf { it >= 0 })
    is SolitaireSource.Column -> {
        val column = board.columns.getOrNull(source.number)
        if (column == null || source.index !in board.hidden[source.number] until column.size) emptyList()
        else column.drop(source.index).takeIf { it.zipWithNext().all { (lower, upper) -> descends(upper, lower) } }.orEmpty()
    }
}

internal fun moveToColumn(board: SolitaireBoard, source: SolitaireSource, target: Int): SolitaireBoard? {
    if (target !in board.columns.indices || source is SolitaireSource.Column && source.number == target) return null
    val cards = sourceCards(board, source)
    val first = cards.firstOrNull() ?: return null
    val last = board.columns[target].lastOrNull()
    if (last == null && cardRank(first) != 12 || last != null && !descends(first, last)) return null
    val removed = removeCards(board, source)
    return removed.copy(columns = removed.columns.replacing(target, removed.columns[target] + cards))
}

internal fun moveToFoundation(board: SolitaireBoard, source: SolitaireSource, target: Int): SolitaireBoard? {
    if (target !in board.foundations.indices || source is SolitaireSource.Foundation) return null
    val card = sourceCards(board, source).singleOrNull() ?: return null
    val previous = board.foundations[target]
    if (cardSuit(card) != target || cardRank(card) != (if (previous == -1) 0 else cardRank(previous) + 1)) return null
    return removeCards(board, source).copy(foundations = board.foundations.replacing(target, card))
}

private fun descends(upper: Int, lower: Int): Boolean =
    cardRank(upper) + 1 == cardRank(lower) && redCard(upper) != redCard(lower)

private fun removeCards(board: SolitaireBoard, source: SolitaireSource): SolitaireBoard = when (source) {
    SolitaireSource.Waste -> board.copy(waste = board.waste.dropLast(1))
    is SolitaireSource.Foundation -> {
        val previous = board.foundations[source.suit]
        board.copy(foundations = board.foundations.replacing(source.suit, if (cardRank(previous) == 0) -1 else previous - 1))
    }
    is SolitaireSource.Column -> {
        val next = board.columns[source.number].take(source.index)
        board.copy(columns = board.columns.replacing(source.number, next),
            hidden = board.hidden.replacing(source.number, minOf(board.hidden[source.number], maxOf(0, next.lastIndex))))
    }
}

private fun <T> List<T>.replacing(index: Int, value: T): List<T> = toMutableList().apply { this[index] = value }

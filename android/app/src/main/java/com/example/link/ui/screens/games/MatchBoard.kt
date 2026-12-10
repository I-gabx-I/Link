package com.example.link.ui.screens.games

import kotlin.math.abs
import kotlin.random.Random

internal const val MATCH_SIZE = 6
internal const val MATCH_KINDS = 6

internal fun matchNeighbors(first: Int, second: Int): Boolean =
    abs(first / MATCH_SIZE - second / MATCH_SIZE) + abs(first % MATCH_SIZE - second % MATCH_SIZE) == 1

internal fun matchedCells(board: List<Int>): Set<Int> = buildSet {
    for (line in 0 until MATCH_SIZE) {
        for (vertical in listOf(false, true)) {
            val cells = (0 until MATCH_SIZE).map { if (vertical) it * MATCH_SIZE + line else line * MATCH_SIZE + it }
            for (offset in 0..MATCH_SIZE - 3) {
                val first = cells[offset]
                val second = cells[offset + 1]
                val third = cells[offset + 2]
                if (board[first] == board[second] && board[second] == board[third]) addAll(listOf(first, second, third))
            }
        }
    }
}

internal fun swapMatch(board: List<Int>, first: Int, second: Int): ArrayList<Int> = ArrayList(board).apply {
    this[first] = board[second]
    this[second] = board[first]
}

internal fun hasMatchMove(board: List<Int>): Boolean = board.indices.any { first ->
    listOf(first + 1, first + MATCH_SIZE).any { second ->
        second in board.indices && matchNeighbors(first, second) && board[first] != board[second] &&
            matchedCells(swapMatch(board, first, second)).isNotEmpty()
    }
}

internal fun newMatchBoard(random: Random = Random.Default): ArrayList<Int> {
    do {
        val board = arrayListOf<Int>()
        repeat(MATCH_SIZE * MATCH_SIZE) { index ->
            val available = (0 until MATCH_KINDS).toMutableList()
            if (index % MATCH_SIZE >= 2 && board[index - 1] == board[index - 2]) available.remove(board[index - 1])
            if (index >= MATCH_SIZE * 2 && board[index - MATCH_SIZE] == board[index - MATCH_SIZE * 2]) {
                available.remove(board[index - MATCH_SIZE])
            }
            board.add(available.random(random))
        }
        if (hasMatchMove(board)) return board
    } while (true)
}

internal fun dropMatchCells(board: List<Int>, removed: Set<Int>, random: Random = Random.Default): ArrayList<Int> {
    val next = ArrayList(board)
    for (column in 0 until MATCH_SIZE) {
        val kept = (0 until MATCH_SIZE).map { it * MATCH_SIZE + column }.filterNot { it in removed }.map(board::get)
        val fresh = List(MATCH_SIZE - kept.size) { random.nextInt(MATCH_KINDS) }
        (fresh + kept).forEachIndexed { row, value -> next[row * MATCH_SIZE + column] = value }
    }
    return next
}

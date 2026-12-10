package com.example.link.ui.screens.games

import kotlin.random.Random

internal enum class TileDirection { LEFT, RIGHT, UP, DOWN }
internal data class MergeMove(val board: ArrayList<Int>, val points: Int)

internal fun moveTiles(board: List<Int>, direction: TileDirection): MergeMove {
    val result = ArrayList(board)
    var points = 0
    repeat(4) { line ->
        val slots = (0..3).map { offset ->
            when (direction) {
                TileDirection.LEFT -> line * 4 + offset
                TileDirection.RIGHT -> line * 4 + 3 - offset
                TileDirection.UP -> offset * 4 + line
                TileDirection.DOWN -> (3 - offset) * 4 + line
            }
        }
        val values = slots.map { board[it] }.filter { it != 0 }
        var index = 0
        var output = 0
        while (index < values.size) {
            val number = values[index++]
            val value = if (values.getOrNull(index) == number) {
                index++
                points += number * 2
                number * 2
            } else number
            result[slots[output++]] = value
        }
        while (output < 4) result[slots[output++]] = 0
    }
    return MergeMove(result, points)
}

internal fun addMosaic(board: List<Int>, random: Random = Random.Default): ArrayList<Int> {
    val free = board.indices.filter { board[it] == 0 }
    return ArrayList(board).apply {
        if (free.isNotEmpty()) this[free.random(random)] = if (random.nextInt(10) == 0) 4 else 2
    }
}

internal fun newMosaics() = addMosaic(addMosaic(List(16) { 0 }))

internal fun canMoveTiles(board: List<Int>): Boolean =
    board.contains(0) || TileDirection.entries.any { moveTiles(board, it).board != board }

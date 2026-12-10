package com.example.link.ui.screens.games

import kotlin.random.Random

internal const val BLOCK_SIZE = 8

internal data class BlockPiece(val cells: List<Pair<Int, Int>>, val label: String) {
    val width = cells.maxOf { it.first } + 1
    val height = cells.maxOf { it.second } + 1
}

internal val blockPieces = listOf(
    BlockPiece(listOf(0 to 0), "Un bloque"),
    BlockPiece(listOf(0 to 0, 1 to 0), "Barra de dos"),
    BlockPiece(listOf(0 to 0, 1 to 0, 2 to 0), "Barra horizontal"),
    BlockPiece(listOf(0 to 0, 0 to 1, 0 to 2), "Barra vertical"),
    BlockPiece(listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1), "Cuadrado"),
    BlockPiece(listOf(0 to 0, 0 to 1, 0 to 2, 1 to 2), "Escuadra izquierda"),
    BlockPiece(listOf(1 to 0, 1 to 1, 1 to 2, 0 to 2), "Escuadra derecha"),
    BlockPiece(listOf(0 to 0, 1 to 0, 2 to 0, 1 to 1), "Forma de te"),
    BlockPiece(listOf(0 to 0, 1 to 0, 1 to 1, 2 to 1), "Escalón"),
)

internal fun emptyBlocks(): ArrayList<Int> = ArrayList(List(BLOCK_SIZE * BLOCK_SIZE) { 0 })
internal fun newBlockTray(random: Random = Random.Default): ArrayList<Int> = ArrayList(blockPieces.indices.shuffled(random).take(3))

internal fun blockFootprint(board: List<Int>, piece: BlockPiece, anchor: Int): List<Int>? {
    val row = anchor / BLOCK_SIZE
    val column = anchor % BLOCK_SIZE
    if (anchor !in board.indices || column + piece.width > BLOCK_SIZE || row + piece.height > BLOCK_SIZE) return null
    return piece.cells.map { (x, y) -> (row + y) * BLOCK_SIZE + column + x }.takeIf { cells -> cells.all { board[it] == 0 } }
}

internal data class BlockMove(val board: ArrayList<Int>, val lines: Int, val points: Int)

internal fun placeBlocks(board: List<Int>, piece: Int, anchor: Int): BlockMove? {
    val footprint = blockFootprint(board, blockPieces[piece], anchor) ?: return null
    val next = ArrayList(board)
    footprint.forEach { next[it] = piece + 1 }
    val completeRows = (0 until BLOCK_SIZE).filter { row -> (0 until BLOCK_SIZE).all { next[row * BLOCK_SIZE + it] != 0 } }
    val completeColumns = (0 until BLOCK_SIZE).filter { column -> (0 until BLOCK_SIZE).all { next[it * BLOCK_SIZE + column] != 0 } }
    for (index in next.indices) {
        if (index / BLOCK_SIZE in completeRows || index % BLOCK_SIZE in completeColumns) next[index] = 0
    }
    val lines = completeRows.size + completeColumns.size
    return BlockMove(next, lines, footprint.size + 10 * lines)
}

internal fun hasBlockMove(board: List<Int>, tray: List<Int>): Boolean = tray.filter { it >= 0 }.any { piece ->
    board.indices.any { blockFootprint(board, blockPieces[piece], it) != null }
}

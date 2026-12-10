package com.example.link.ui.screens.games

import kotlin.random.Random

internal data class SudokuPuzzle(val clues: ArrayList<Int>, val solution: ArrayList<Int>)

internal fun newSudoku(extraBlanks: Boolean, random: Random = Random.Default): SudokuPuzzle {
    val digits = (1..9).shuffled(random)
    fun groups() = (0..2).shuffled(random).flatMap { group -> (0..2).shuffled(random).map { group * 3 + it } }
    val rows = groups()
    val columns = groups()
    val solution = ArrayList(rows.flatMap { row -> columns.map { column -> digits[(row * 3 + row / 3 + column) % 9] } })
    val clues = ArrayList(solution)
    var removed = 0
    val target = if (extraBlanks) 49 else 36
    for (index in solution.indices.shuffled(random)) {
        clues[index] = 0
        if (countSudokuSolutions(clues) == 1) removed++ else clues[index] = solution[index]
        if (removed == target) break
    }
    return SudokuPuzzle(clues, solution)
}

internal fun countSudokuSolutions(board: List<Int>): Int {
    val entries = board.toIntArray()
    val rowMasks = IntArray(9)
    val columnMasks = IntArray(9)
    val blockMasks = IntArray(9)
    fun box(index: Int) = (index / 27) * 3 + (index % 9) / 3

    for (index in entries.indices) {
        val value = entries[index]
        if (value == 0) continue
        val bit = 1 shl value
        val row = index / 9
        val column = index % 9
        val block = box(index)
        if ((rowMasks[row] or columnMasks[column] or blockMasks[block]) and bit != 0) return 0
        rowMasks[row] = rowMasks[row] or bit
        columnMasks[column] = columnMasks[column] or bit
        blockMasks[block] = blockMasks[block] or bit
    }

    fun search(): Int {
        var position = -1
        var possible = 0
        var least = 10
        for (index in entries.indices) {
            if (entries[index] != 0) continue
            val mask = (rowMasks[index / 9] or columnMasks[index % 9] or blockMasks[box(index)]).inv() and 0x3FE
            val choices = Integer.bitCount(mask)
            if (choices == 0) return 0
            if (choices < least) {
                position = index
                possible = mask
                least = choices
                if (choices == 1) break
            }
        }
        if (position < 0) return 1
        val row = position / 9
        val column = position % 9
        val block = box(position)
        var count = 0
        while (possible != 0 && count < 2) {
            val bit = possible and -possible
            possible = possible xor bit
            entries[position] = Integer.numberOfTrailingZeros(bit)
            rowMasks[row] = rowMasks[row] or bit
            columnMasks[column] = columnMasks[column] or bit
            blockMasks[block] = blockMasks[block] or bit
            count += search()
            rowMasks[row] = rowMasks[row] xor bit
            columnMasks[column] = columnMasks[column] xor bit
            blockMasks[block] = blockMasks[block] xor bit
            entries[position] = 0
        }
        return count
    }
    return search()
}

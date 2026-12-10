package com.example.link.ui.screens.games

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GameBoardsTest {
    @Test
    fun generatedBoardsAreUnsolvedPermutationsWithEvenInversionParity() {
        val random = Random(2026)
        repeat(150) {
            val board = newPuzzle(random)
            assertEquals((0..8).toList(), board.sorted())
            assertNotEquals(completedPuzzle, board)
            val tiles = board.filter { it != 0 }
            val inversions = tiles.indices.sumOf { index -> tiles.drop(index + 1).count { it < tiles[index] } }
            assertEquals(0, inversions % 2)
        }
    }

    @Test
    fun aTileOnlyMovesIntoAnAdjacentGap() {
        assertNull(slideTile(completedPuzzle, 6))
        assertNull(slideTile(completedPuzzle, 8))
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7, 0, 8), slideTile(completedPuzzle, 7))
        assertEquals(listOf(1, 2, 3, 4, 5, 0, 7, 8, 6), slideTile(completedPuzzle, 5))
    }

    @Test
    fun accentsAreOptionalButEnyeRemainsDistinct() {
        assertEquals("CAFE", normalizeWord("  café "))
        assertEquals("PIÑA", normalizeWord("pin\u0303a"))
        assertEquals("PINA", normalizeWord("pina"))
    }
}

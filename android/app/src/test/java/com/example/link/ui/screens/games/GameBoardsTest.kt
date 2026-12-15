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

    @Test
    fun gameCommandsStayOnThePhoneWithoutInterceptingExternalSearches() {
        assertEquals(GameDestination.CATALOG, requestedGame("GUARDIAN, quiero jugar por favor"))
        assertEquals(GameDestination.WORD, requestedGame("Quiero jugar al Wordle"))
        assertEquals(GameDestination.MERGE, requestedGame("Abre el 2048"))
        assertEquals(GameDestination.SUDOKU, requestedGame("Abre el sudoku"))
        assertEquals(GameDestination.BLOCKS, requestedGame("Quiero jugar a encaja piezas"))
        assertNull(requestedGame("Busca videos de juegos en YouTube"))
        assertNull(requestedGame("Llama a alguien para jugar"))
        assertNull(requestedGame("No quiero jugar"))
    }

    @Test
    fun gameKeywordsWorkAnywhereInThePhrase() {
        assertEquals(GameDestination.SUDOKU, requestedGame("Estoy aburrido, quiero jugar sudoku"))
        assertEquals(GameDestination.CATALOG, requestedGame("Me gustaría jugar un rato"))
        assertEquals(GameDestination.SOLITAIRE, requestedGame("Ponme el solitario por favor"))
        assertEquals(GameDestination.CATALOG, requestedGame("Estoy aburrida"))
        assertNull(requestedGame("Quiero descargar un juego de sudoku"))
        assertNull(requestedGame("Instala una aplicación de juegos"))
        assertNull(requestedGame("Llama a María"))
    }

    @Test
    fun exactLettersUseUpDuplicatesBeforeOtherMatches() {
        assertEquals(
            listOf(LetterMark.ABSENT, LetterMark.EXACT, LetterMark.ELSEWHERE, LetterMark.ABSENT, LetterMark.EXACT),
            markGuess("AAMMA", "MANTA"),
        )
        assertEquals(List(5) { LetterMark.EXACT }, markGuess("LLAVE", "LLAVE"))
        check(wordClues.all { it.answer.length == 5 && it.answer in knownWords })
    }

    @Test
    fun mosaicsMergeOneTimePerTileInEitherDirection() {
        val source = listOf(2, 2, 4, 4) + List(12) { 0 }
        val left = moveTiles(source, TileDirection.LEFT)
        assertEquals(listOf(4, 8, 0, 0), left.board.take(4))
        assertEquals(12, left.points)
        assertEquals(listOf(0, 0, 4, 8), moveTiles(source, TileDirection.RIGHT).board.take(4))
        val full = listOf(2,4,2,4, 4,2,4,2, 2,4,2,4, 4,2,4,2)
        assertEquals(false, canMoveTiles(full))
    }

    @Test
    fun largerPuzzleKeepsTheParityRequiredForAValidFourColumnBoard() {
        val random = Random(2026)
        repeat(80) {
            val board = newPuzzle(random, size = 4)
            assertNotEquals(solvedPuzzle(4), board)
            assertEquals((0..15).toList(), board.sorted())
            val tiles = board.filter { it != 0 }
            val inversions = tiles.indices.sumOf { index -> tiles.drop(index + 1).count { it < tiles[index] } }
            val rowFromBottom = 4 - board.indexOf(0) / 4
            assertEquals(1, (inversions + rowFromBottom) % 2)
        }
    }
}

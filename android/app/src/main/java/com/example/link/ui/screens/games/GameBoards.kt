package com.example.link.ui.screens.games

import java.text.Normalizer
import kotlin.math.abs
import kotlin.random.Random

internal val completedPuzzle = (1..8).toList() + 0

internal fun slideTile(board: List<Int>, position: Int): ArrayList<Int>? {
    val gap = board.indexOf(0)
    if (!adjacent(position, gap)) return null
    return ArrayList(board).apply {
        this[gap] = this[position]
        this[position] = 0
    }
}

internal fun newPuzzle(random: Random = Random.Default): ArrayList<Int> {
    var board = ArrayList(completedPuzzle)
    var gap = board.lastIndex
    var previousGap = -1
    // An odd number of legal moves cannot return the gap to the solved square.
    repeat(41) {
        val next = board.indices.filter { it != previousGap && adjacent(it, gap) }.random(random)
        board = checkNotNull(slideTile(board, next))
        previousGap = gap
        gap = next
    }
    return board
}

private fun adjacent(first: Int, second: Int): Boolean =
    abs(first / 3 - second / 3) + abs(first % 3 - second % 3) == 1

internal fun normalizeWord(value: String): String =
    Normalizer.normalize(value.trim().uppercase(), Normalizer.Form.NFD)
        .replace("N\u0303", "Ñ")
        .filter { it in 'A'..'Z' || it == 'Ñ' }

internal data class WordClue(val answer: String, val clue: String)

internal val wordClues = listOf(
    WordClue("UVA", "Fruta pequeña que crece en racimos."),
    WordClue("LUNA", "Se ve en el cielo de noche y cambia de fase."),
    WordClue("PAN", "Se hace con harina y se hornea."),
    WordClue("CAFE", "Bebida caliente que se prepara con granos tostados."),
    WordClue("MAIZ", "Grano con el que se preparan las tortillas."),
    WordClue("PIÑA", "Fruta tropical con corona de hojas y cáscara áspera."),
    WordClue("GATO", "Animal que maúlla."),
    WordClue("PATO", "Ave que nada y hace cua cua."),
    WordClue("ABEJA", "Insecto que produce miel."),
    WordClue("OSO", "Animal grande y peludo que suele aparecer junto a un tarro de miel en cuentos."),
    WordClue("ROSA", "Flor que suele tener espinas en el tallo."),
    WordClue("RIO", "Corriente de agua que fluye por la tierra."),
    WordClue("NUBE", "Masa blanca o gris que vemos en el cielo."),
    WordClue("SOL", "Estrella que ilumina la Tierra durante el día."),
    WordClue("LAGO", "Masa de agua rodeada de tierra."),
    WordClue("MAR", "Gran extensión de agua salada."),
    WordClue("PINO", "Árbol que tiene agujas y produce piñas."),
    WordClue("FLOR", "Parte de una planta que puede tener pétalos de colores."),
    WordClue("TAZA", "Recipiente con asa para tomar café o té."),
    WordClue("MESA", "Mueble donde se suele servir la comida."),
    WordClue("SILLA", "Mueble con respaldo para sentarse."),
    WordClue("CAMA", "Mueble que se usa para dormir."),
    WordClue("LLAVE", "Lo que se gira en una cerradura para abrirla."),
    WordClue("VELA", "Objeto de cera con una mecha que se enciende."),
    WordClue("LIBRO", "Tiene páginas y puede contar una historia."),
    WordClue("FOTO", "Imagen que se toma con una cámara."),
    WordClue("RELOJ", "Sirve para saber la hora."),
    WordClue("RADIO", "Aparato para escuchar emisoras."),
    WordClue("BOLSA", "Sirve para cargar las compras."),
    WordClue("LAPIZ", "Se usa para escribir y su trazo se puede borrar."),
)

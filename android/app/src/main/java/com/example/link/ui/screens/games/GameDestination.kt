package com.example.link.ui.screens.games

internal enum class GameDestination(val id: String) {
    CATALOG("catalogo"), PUZZLE("rompecabezas"), WORD("cinco-letras"), MERGE("mosaicos"),
    MATCH("combina"), SUDOKU("sudoku"), BLOCKS("encaja"), SOLITAIRE("solitario"),
}

private val gamePhrase = Regex("""^(?:(?:puedo|podemos|puedes|quiero|quisiera|me gustaria) )?(?:jugar|abrir|abre|abri|iniciar|inicia|muestra|muestrame|pon|ponme|vamos a jugar)(?: (.*))?$""")

internal fun requestedGame(message: String): GameDestination? {
    val phrase = normalizeSpanish(message).lowercase().replace(Regex("[^a-zñ0-9]+"), " ").trim()
        .removePrefix("guardian ").removeSuffix(" por favor").removeSuffix(" porfa")
    val target = gamePhrase.matchEntire(phrase)?.groupValues?.get(1)?.trim() ?: phrase
    return when (target.removePrefix("a ").removePrefix("al ").removePrefix("el ")
        .removePrefix("la ").removePrefix("un ").removePrefix("una ").removePrefix("los ")) {
        "", "juego", "juegos", "minijuegos", "algo", "menu de juegos", "directamente" ->
            GameDestination.CATALOG.takeIf { phrase.isNotEmpty() }
        "rompecabezas", "rompecabezas deslizante", "puzzle", "juego del rompecabezas" -> GameDestination.PUZZLE
        "wordle", "cinco letras", "palabra con pista", "juego de palabras" -> GameDestination.WORD
        "2048", "juego 2048", "juego de 2048", "dos mil cuarenta y ocho", "mosaicos", "mosaicos dobles" -> GameDestination.MERGE
        "combina colores", "combina", "candy crush", "combinar colores" -> GameDestination.MATCH
        "sudoku", "sudocu" -> GameDestination.SUDOKU
        "encaja piezas", "encajar piezas", "bloques", "encaja", "tetris de bloques" -> GameDestination.BLOCKS
        "solitario", "solitario de cartas", "juego de cartas" -> GameDestination.SOLITAIRE
        else -> null
    }
}

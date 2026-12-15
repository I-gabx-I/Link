package com.example.link.ui.screens.games

internal enum class GameDestination(val id: String) {
    CATALOG("catalogo"), PUZZLE("rompecabezas"), WORD("cinco-letras"), MERGE("mosaicos"),
    MATCH("combina"), SUDOKU("sudoku"), BLOCKS("encaja"), SOLITAIRE("solitario"),
}

private val gamePhrase = Regex("""^(?:(?:puedo|podemos|puedes|quiero|quisiera|me gustaria) )?(?:jugar|abrir|abre|abri|iniciar|inicia|muestra|muestrame|pon|ponme|vamos a jugar)(?: (.*))?$""")

// Nombres de juego que valen en cualquier parte de la frase ("estoy aburrido, quiero jugar sudoku")
private val gameKeywords: List<Pair<GameDestination, List<String>>> = listOf(
    GameDestination.PUZZLE to listOf("rompecabezas", "puzzle"),
    GameDestination.WORD to listOf("wordle", "cinco letras", "palabra con pista", "juego de palabras"),
    GameDestination.MERGE to listOf("2048", "dos mil cuarenta y ocho", "mosaicos"),
    GameDestination.MATCH to listOf("candy crush", "combina colores", "combinar colores"),
    GameDestination.SUDOKU to listOf("sudoku", "sudocu"),
    GameDestination.BLOCKS to listOf("tetris", "bloques", "encaja piezas", "encajar piezas"),
    GameDestination.SOLITAIRE to listOf("solitario", "juego de cartas", "cartas"),
)

// Sin nombre de juego, estas palabras llevan al catálogo
private val catalogKeywords = listOf("jugar", "juego", "juegos", "minijuegos", "aburrido", "aburrida")

// Si aparece alguna, la frase no se intercepta y sigue al servidor.
// Las primeras son búsquedas de apps; el resto, frases que no piden jugar ("no quiero jugar", "llama a…", "busca videos de juegos")
private val notAGameRequest = listOf(
    "descargar", "descarga", "instalar", "instala", "play store", "tienda", "aplicacion de",
    "no", "llama", "llamar", "busca", "buscar", "youtube", "video", "videos",
)

internal fun requestedGame(message: String): GameDestination? {
    val phrase = normalizeSpanish(message).lowercase().replace(Regex("[^a-zñ0-9]+"), " ").trim()
        .removePrefix("guardian ").removeSuffix(" por favor").removeSuffix(" porfa")
    exactGame(phrase)?.let { return it }
    val padded = " $phrase "
    fun mentions(word: String) = padded.contains(" $word ")
    if (notAGameRequest.any(::mentions)) return null
    gameKeywords.firstOrNull { (_, names) -> names.any(::mentions) }?.let { return it.first }
    return GameDestination.CATALOG.takeIf { catalogKeywords.any(::mentions) }
}

private fun exactGame(phrase: String): GameDestination? {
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

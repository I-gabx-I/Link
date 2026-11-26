package com.example.link.data

// Búsqueda tolerante de PDF por nombre. Es lógica pura (sin Android) para poder probarla con tests.
//
// Los PDF se guardan con números, guiones y guiones bajos ("Poliza_GT-2026_0012.pdf"), así que no se
// compara el texto tal cual: nombre y consulta se normalizan a palabras sueltas y se puntúan.
object DocumentMatcher {

    // Palabras que no ayudan a identificar un archivo ("el PDF del seguro" -> "seguro")
    private val STOPWORDS = setOf(
        "el", "la", "los", "las", "un", "una", "unos", "unas", "de", "del", "al", "mi", "mis", "tu", "tus",
        "y", "o", "en", "que", "con", "por", "para", "pdf", "documento", "documentos", "archivo", "archivos",
        "busca", "buscar", "lee", "leer", "abre", "abrir", "dime", "resume", "resumen", "sobre", "es"
    )

    // Palabras que piden "el más reciente" en vez de un nombre
    private val LATEST_WORDS = setOf(
        "ultimo", "ultima", "reciente", "recientes", "nuevo", "nueva", "descargue", "descargado", "descargada",
        "guarde", "guardado", "guardada", "baje"
    )

    // Minúsculas, sin tildes y con todo lo que no sea una letra (_ - . dígitos, paréntesis) convertido en espacio
    fun words(text: String): List<String> =
        text.normalizedForSearch()
            .replace(Regex("[^a-z]+"), " ")
            .split(' ')
            .filter { it.isNotEmpty() }

    private fun queryWords(query: String): List<String> =
        words(query).filter { it !in STOPWORDS }

    // "el último PDF", "el PDF que descargué", "el PDF" a secas: se usa el más reciente
    fun wantsLatest(query: String): Boolean {
        // Sin ninguna palabra que identifique un archivo, aparte de las que piden "el más reciente"
        // (una consulta solo de dígitos, como "0012", sí busca un nombre)
        if (query.any { it.isDigit() } && words(query).isEmpty()) return false
        return queryWords(query).all { it in LATEST_WORDS }
    }

    /** Puntaje de un nombre de archivo para una consulta: cuántas palabras de la consulta aparecen en él. */
    fun score(query: String, fileName: String): Score {
        val wanted = queryWords(query).filter { it !in LATEST_WORDS }.distinct()
        val nameWords = words(fileName).filter { it != "pdf" }
        var total = 0
        var matched = 0
        for (w in wanted) {
            val best = nameWords.maxOfOrNull { n -> wordScore(w, n) } ?: 0
            if (best > 0) matched++
            total += best
        }
        return Score(total, matched, wanted.size)
    }

    // Palabra completa 3; coincidencia parcial ("poliz" con "poliza", o al revés) 2; contenida 1
    private fun wordScore(wanted: String, nameWord: String): Int = when {
        wanted == nameWord -> 3
        wanted.length >= 3 && nameWord.startsWith(wanted) -> 2
        nameWord.length >= 4 && wanted.startsWith(nameWord) -> 2
        wanted.length >= 4 && nameWord.contains(wanted) -> 1
        nameWord.length >= 4 && wanted.contains(nameWord) -> 1
        else -> 0
    }

    data class Score(val total: Int, val matched: Int, val wantedCount: Int) {
        // Una coincidencia "clara" necesita al menos una palabra buena y cubrir la mitad de lo pedido
        val isClear: Boolean get() = wantedCount > 0 && total >= 2 && matched * 2 >= wantedCount
    }

    /**
     * Elige el PDF para la consulta. Los archivos deben venir ordenados del más reciente al más antiguo.
     * Devuelve null si no hay una coincidencia clara (entonces se le pregunta al asistente o a la persona).
     * Ante un empate de puntaje gana el más reciente (el primero de la lista).
     */
    fun <T> pickClear(query: String, files: List<T>, nameOf: (T) -> String): T? {
        if (files.isEmpty()) return null
        if (wantsLatest(query)) return files.first()
        var best: T? = null
        var bestScore = Score(0, 0, 0)
        for (f in files) {
            val s = score(query, nameOf(f))
            if (s.total > bestScore.total) {
                best = f
                bestScore = s
            }
        }
        return if (best != null && bestScore.isClear) best else null
    }
}

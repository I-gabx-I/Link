package com.example.link.ui.screens.games

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.link.ui.components.LinkCard
import com.example.link.ui.components.PrimaryButton
import com.example.link.ui.components.SecondaryButton
import com.example.link.ui.theme.LinkBackground
import com.example.link.ui.theme.LinkBlueSoft
import com.example.link.ui.theme.LinkBorder
import com.example.link.ui.theme.LinkInk
import com.example.link.ui.theme.LinkMuted
import com.example.link.ui.theme.LinkSuccessSoft
import com.example.link.ui.theme.LinkSurface

private enum class Game(val title: String, val guide: String) {
    PAIRS("Parejas", "Toca dos cartas y encuentra los dibujos iguales."),
    PUZZLE("Rompecabezas", "Toca una ficha junto al espacio vacío. Ordena del 1 al 8, de arriba hacia abajo."),
    WORD("Palabra con pista", "Lee la pista y escribe la palabra que crees que encaja."),
}

@Composable
fun GamesScreen(onHome: () -> Unit) {
    var game by rememberSaveable { mutableStateOf<Game?>(null) }
    val savedGames = rememberSaveableStateHolder()
    BackHandler(enabled = game != null) { game = null }

    Column(
        modifier = Modifier.fillMaxSize().background(LinkBackground).safeDrawingPadding()
            .verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SecondaryButton("Volver al inicio", onHome)
            val selected = game
            if (selected == null) {
                Text("Juegos", style = MaterialTheme.typography.headlineLarge)
                Text("Elige un juego y disfruta a tu ritmo.", color = LinkMuted)
                Game.entries.forEach { choice ->
                    LinkCard {
                        Text(choice.title, style = MaterialTheme.typography.titleLarge)
                        Text(choice.guide, modifier = Modifier.padding(vertical = 8.dp), color = LinkMuted)
                        PrimaryButton("Jugar a ${choice.title.lowercase()}", { game = choice })
                    }
                }
            } else {
                Text(selected.title, style = MaterialTheme.typography.headlineLarge)
                Text(selected.guide, color = LinkMuted, style = MaterialTheme.typography.bodyLarge)
                savedGames.SaveableStateProvider(selected.name) {
                    when (selected) {
                        Game.PAIRS -> PairsGame()
                        Game.PUZZLE -> PuzzleGame()
                        Game.WORD -> WordGame()
                    }
                }
                SecondaryButton("Ver todos los juegos", { game = null })
            }
        }
    }
}

private val pairCards = listOf("🍎" to "manzana", "☀️" to "sol", "🐱" to "gato", "🌷" to "flor")

private fun shufflePairs() = ArrayList((pairCards.indices.toList() + pairCards.indices).shuffled())

@Composable
private fun PairsGame() {
    var cards by rememberSaveable { mutableStateOf(shufflePairs()) }
    var matched by rememberSaveable { mutableStateOf(arrayListOf<Int>()) }
    var first by rememberSaveable { mutableStateOf(-1) }
    var second by rememberSaveable { mutableStateOf(-1) }
    val pairCount = matched.size / 2

    GameStatus(when {
        pairCount == pairCards.size -> "¡Encontraste todas las parejas!"
        second >= 0 -> "Son diferentes. Toca otra carta para continuar."
        else -> "Parejas encontradas: $pairCount de ${pairCards.size}"
    })
    Board(cards.size, columns = 2) { position, modifier ->
        val found = position in matched
        val revealed = found || position == first || position == second
        val (symbol, name) = pairCards[cards[position]]
        GameTile(
            label = when {
                found -> "Carta ${position + 1}, $name, pareja encontrada"
                revealed -> "Carta ${position + 1}, $name"
                else -> "Voltear carta ${position + 1}"
            },
            text = if (revealed) symbol else "?",
            modifier = modifier,
            color = when {
                found -> LinkSuccessSoft
                revealed -> LinkBlueSoft
                else -> LinkSurface
            },
            enabled = !found && position != first && position != second,
            onClick = {
                if (first == -1 || second >= 0) {
                    first = position
                    second = -1
                } else if (cards[first] == cards[position]) {
                    matched = ArrayList(matched + listOf(first, position))
                    first = -1
                } else {
                    second = position
                }
            },
        )
    }
    SecondaryButton("Nueva partida", {
        cards = shufflePairs()
        matched = arrayListOf()
        first = -1
        second = -1
    })
}

@Composable
private fun PuzzleGame() {
    var board by rememberSaveable { mutableStateOf(newPuzzle()) }
    var moves by rememberSaveable { mutableStateOf(0) }
    val solved = board == completedPuzzle
    GameStatus(if (solved) "¡Lo ordenaste en $moves movimientos!" else "Movimientos: $moves")
    Board(board.size, columns = 3) { position, modifier ->
        val number = board[position]
        val nextBoard = if (solved || number == 0) null else slideTile(board, position)
        GameTile(
            label = when {
                number == 0 -> "Espacio vacío"
                nextBoard != null -> "Mover ficha $number"
                else -> "Ficha $number"
            },
            text = if (number == 0) "" else number.toString(),
            modifier = modifier,
            color = if (solved) LinkSuccessSoft else if (nextBoard != null) LinkBlueSoft else LinkSurface,
            enabled = nextBoard != null,
            onClick = {
                if (board != completedPuzzle) {
                    slideTile(board, position)?.let {
                        board = it
                        moves++
                    }
                }
            },
        )
    }
    SecondaryButton("Nuevo rompecabezas", {
        board = newPuzzle()
        moves = 0
    })
}

@Composable
private fun WordGame() {
    var index by rememberSaveable { mutableStateOf(wordClues.indices.random()) }
    var guess by rememberSaveable { mutableStateOf("") }
    var feedback by rememberSaveable { mutableStateOf("") }
    var solved by rememberSaveable { mutableStateOf(false) }
    var hint by rememberSaveable { mutableStateOf(false) }
    val puzzle = wordClues[index]
    val focus = LocalFocusManager.current
    val checkGuess: () -> Unit = {
        val spelling = normalizeWord(guess)
        when {
            spelling.length != puzzle.answer.length -> feedback = "Escribe ${puzzle.answer.length} letras."
            spelling == puzzle.answer -> {
                feedback = "¡Correcto! La palabra era ${puzzle.answer}."
                solved = true
                focus.clearFocus()
            }
            else -> {
                val exact = puzzle.answer.indices.count { puzzle.answer[it] == spelling[it] }
                feedback = when (exact) {
                    0 -> "Todavía no hay letras en su lugar. Inténtalo de nuevo."
                    1 -> "Una letra está en su lugar. Inténtalo de nuevo."
                    else -> "$exact letras están en su lugar. Inténtalo de nuevo."
                }
            }
        }
    }

    LinkCard {
        Text(puzzle.clue, style = MaterialTheme.typography.titleLarge)
        Text("${puzzle.answer.length} letras", modifier = Modifier.padding(top = 8.dp), color = LinkMuted)
        if (hint) Text("Empieza con ${puzzle.answer.first()}.", modifier = Modifier.padding(top = 8.dp))
    }
    if (feedback.isNotEmpty()) GameStatus(feedback)
    if (solved) {
        PrimaryButton("Siguiente palabra", {
            index = (index + 1) % wordClues.size
            guess = ""
            feedback = ""
            solved = false
            hint = false
        })
    } else {
        OutlinedTextField(
            value = guess,
            onValueChange = { guess = it.take(32) },
            label = { Text("Tu palabra") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { checkGuess() }),
        )
        PrimaryButton("Comprobar palabra", checkGuess, enabled = guess.isNotBlank())
        if (!hint) SecondaryButton("Ver la primera letra", { hint = true })
    }
}

@Composable
private fun GameStatus(text: String) {
    Text(text, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = LinkInk,
        style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun Board(size: Int, columns: Int, tile: @Composable (Int, Modifier) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (0 until size).chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { tile(it, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun GameTile(
    label: String,
    text: String,
    modifier: Modifier,
    color: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 54.dp, max = 100.dp).aspectRatio(1.8f)
            .semantics { contentDescription = label },
        shape = RoundedCornerShape(16.dp),
        color = color,
        border = BorderStroke(1.dp, LinkBorder),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(text, modifier = Modifier.clearAndSetSemantics {}, color = LinkInk,
                fontSize = 30.sp, fontWeight = FontWeight.Bold)
        }
    }
}

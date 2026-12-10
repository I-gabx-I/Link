package com.example.link.ui.screens.games

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.link.ui.components.SecondaryButton
import com.example.link.ui.theme.LinkBackground
import com.example.link.ui.theme.LinkBlue
import com.example.link.ui.theme.LinkBlueSoft
import com.example.link.ui.theme.LinkBorder
import com.example.link.ui.theme.LinkInk
import com.example.link.ui.theme.LinkMuted
import com.example.link.ui.theme.LinkSuccessSoft
import com.example.link.ui.theme.LinkSurface

private data class GameInfo(val title: String, val guide: String, val symbol: String, val tint: Color)

private val games = linkedMapOf(
    GameDestination.PAIRS to GameInfo("Parejas", "Encuentra los dibujos iguales en el tablero.", "✿", Color(0xFFF8DED5)),
    GameDestination.PUZZLE to GameInfo("Rompecabezas", "Desliza las piezas hacia el hueco para reconstruir el paisaje.", "⛰", Color(0xFFDDEBE3)),
    GameDestination.WORD to GameInfo("Cinco letras", "Deduce la palabra con pistas para cada letra.", "Aa", Color(0xFFF7E8C4)),
    GameDestination.TRIVIA to GameInfo("Trivia abierta", "Responde a tu manera y acumula puntos.", "?", Color(0xFFE8E2F4)),
    GameDestination.MERGE to GameInfo("Mosaicos dobles", "Combina fichas iguales para superar tu propia marca.", "2×", Color(0xFFDCEBEE)),
)

@Composable
internal fun GamesScreen(initialGame: GameDestination, onHome: () -> Unit) {
    var game by rememberSaveable(initialGame) { mutableStateOf(initialGame) }
    val savedGames = rememberSaveableStateHolder()
    val selected = games[game]
    val scroll = rememberScrollState()
    androidx.compose.runtime.LaunchedEffect(game) { scroll.scrollTo(0) }
    BackHandler(enabled = selected != null) { game = GameDestination.CATALOG }

    Column(
        modifier = Modifier.fillMaxSize().background(LinkBackground).safeDrawingPadding()
            .verticalScroll(scroll).padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SecondaryButton(if (selected == null) "Volver al asistente" else "Volver a juegos", {
                if (selected == null) onHome() else game = GameDestination.CATALOG
            })
            if (selected == null) {
                Text("Juegos", style = MaterialTheme.typography.headlineLarge, color = LinkInk)
                Text("Elige un juego para disfrutar a tu ritmo.", color = LinkMuted)
                games.forEach { (destination, info) ->
                    Surface(
                        onClick = { game = destination },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 82.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = LinkSurface,
                        border = BorderStroke(1.dp, LinkBorder),
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            GameSymbol(info)
                            Column(Modifier.weight(1f)) {
                                Text(info.title, style = MaterialTheme.typography.titleMedium, color = LinkInk)
                                Text(info.guide, style = MaterialTheme.typography.bodyMedium, color = LinkMuted)
                            }
                            Text("›", color = LinkBlue, fontSize = 26.sp, modifier = Modifier.clearAndSetSemantics {})
                        }
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GameSymbol(selected)
                    Text(selected.title, style = MaterialTheme.typography.headlineMedium, color = LinkInk)
                }
                Text(selected.guide, color = LinkMuted, style = MaterialTheme.typography.bodyLarge)
                savedGames.SaveableStateProvider(game.name) {
                    when (game) {
                        GameDestination.PAIRS -> PairsGame()
                        GameDestination.PUZZLE -> PuzzleGame()
                        GameDestination.WORD -> WordGame()
                        GameDestination.TRIVIA -> TriviaGame()
                        GameDestination.MERGE -> MosaicsGame()
                        GameDestination.CATALOG -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun GameSymbol(info: GameInfo) {
    Box(Modifier.size(48.dp).background(info.tint, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
        Text(info.symbol, color = LinkInk, fontWeight = FontWeight.Bold, fontSize = 22.sp,
            modifier = Modifier.clearAndSetSemantics {})
    }
}

private val pairCards = listOf("🍎" to "manzana", "☀️" to "sol", "🐱" to "gato", "🌷" to "flor",
    "🦋" to "mariposa", "🐢" to "tortuga")

private fun shufflePairs(count: Int) = ArrayList(((0 until count).toList() + (0 until count)).shuffled())

@Composable
private fun PairsGame() {
    var count by rememberSaveable { mutableStateOf(4) }
    var cards by rememberSaveable { mutableStateOf(shufflePairs(4)) }
    var matched by rememberSaveable { mutableStateOf(arrayListOf<Int>()) }
    var first by rememberSaveable { mutableStateOf(-1) }
    var second by rememberSaveable { mutableStateOf(-1) }
    var turns by rememberSaveable { mutableStateOf(0) }

    fun reset(newCount: Int) {
        count = newCount
        cards = shufflePairs(count)
        matched = arrayListOf()
        first = -1
        second = -1
        turns = 0
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = count == 4, onClick = { if (count != 4) reset(4) }, label = { Text("4 parejas") })
        FilterChip(selected = count == 6, onClick = { if (count != 6) reset(6) }, label = { Text("6 parejas") })
    }
    val pairCount = matched.size / 2
    GameStatus(when {
        pairCount == count -> "¡Todas las parejas en $turns turnos!"
        second >= 0 -> "Son diferentes. Toca otra carta para continuar."
        else -> "$pairCount de $count parejas · $turns turnos"
    })
    Board(cards.size, if (count == 4) 2 else 3) { position, modifier ->
        val found = position in matched
        val revealed = found || position == first || position == second
        val (symbol, name) = pairCards[cards[position]]
        val color by animateColorAsState(when {
            found -> LinkSuccessSoft
            revealed -> LinkBlueSoft
            else -> LinkSurface
        }, label = "Carta")
        Surface(
            onClick = {
                if (first == -1 || second >= 0) {
                    first = position
                    second = -1
                } else {
                    turns++
                    if (cards[first] == cards[position]) {
                        matched = ArrayList(matched + listOf(first, position))
                        first = -1
                    } else second = position
                }
            },
            enabled = !revealed,
            modifier = modifier.heightIn(min = 52.dp, max = 86.dp).aspectRatio(1.65f).semantics {
                contentDescription = if (revealed) "Carta ${position + 1}, $name${if (found) ", pareja encontrada" else ""}"
                else "Voltear carta ${position + 1}"
            },
            color = color,
            border = BorderStroke(if (revealed) 2.dp else 1.dp, if (revealed) LinkBlue else LinkBorder),
            shape = RoundedCornerShape(14.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(if (revealed) symbol else "✦", color = LinkBlue, fontSize = 30.sp,
                    modifier = Modifier.clearAndSetSemantics {})
            }
        }
    }
    SecondaryButton("Nueva partida", { reset(count) })
}

@Composable
internal fun GameStatus(text: String) {
    Text(text, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = LinkInk,
        style = MaterialTheme.typography.titleMedium)
}

@Composable
internal fun Board(size: Int, columns: Int, tile: @Composable (Int, Modifier) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        (0 until size).chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { tile(it, Modifier.weight(1f)) }
            }
        }
    }
}

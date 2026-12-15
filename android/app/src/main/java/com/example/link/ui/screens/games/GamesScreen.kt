package com.example.link.ui.screens.games

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.link.ui.components.SecondaryButton
import com.example.link.ui.theme.LinkBackground
import com.example.link.ui.theme.LinkBlue
import com.example.link.ui.theme.LinkBorder
import com.example.link.ui.theme.LinkInk
import com.example.link.ui.theme.LinkMuted
import com.example.link.ui.theme.LinkSurface

private data class GameInfo(val title: String, val guide: String, val symbol: String, val tint: Color)

private val games = linkedMapOf(
    GameDestination.PUZZLE to GameInfo("Rompecabezas", "Desliza las piezas hacia el espacio libre para reconstruir el paisaje.", "⛰", Color(0xFFDDEBE3)),
    GameDestination.WORD to GameInfo("Cinco letras", "Deduce la palabra con pistas para cada letra.", "Aa", Color(0xFFF7E8C4)),
    GameDestination.MERGE to GameInfo("Mosaicos dobles", "Combina fichas iguales para superar tu propia marca.", "2×", Color(0xFFDCEBEE)),
    GameDestination.MATCH to GameInfo("Combina colores", "Intercambia piezas y haz grupos de tres.", "✿", Color(0xFFF8DED5)),
    GameDestination.SUDOKU to GameInfo("Sudoku", "Completa el tablero con números del 1 al 9.", "9", Color(0xFFE6E3F1)),
    GameDestination.BLOCKS to GameInfo("Encaja piezas", "Coloca figuras y completa líneas a tu ritmo.", "▦", Color(0xFFF3E5CC)),
    GameDestination.SOLITAIRE to GameInfo("Solitario", "Ordena las cartas y completa los cuatro palos.", "♠", Color(0xFFDCEBE5)),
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
                        GameDestination.PUZZLE -> PuzzleGame()
                        GameDestination.WORD -> WordGame()
                        GameDestination.MERGE -> MosaicsGame()
                        GameDestination.MATCH -> MatchGame()
                        GameDestination.SUDOKU -> SudokuGame()
                        GameDestination.BLOCKS -> BlockGame()
                        GameDestination.SOLITAIRE -> SolitaireGame()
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

@Composable
internal fun GameStatus(text: String) {
    Text(text, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = LinkInk,
        style = MaterialTheme.typography.titleMedium)
}

@Composable
internal fun Board(size: Int, columns: Int, gap: Dp = 6.dp, tile: @Composable (Int, Modifier) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        (0 until size).chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEach { tile(it, Modifier.weight(1f)) }
            }
        }
    }
}

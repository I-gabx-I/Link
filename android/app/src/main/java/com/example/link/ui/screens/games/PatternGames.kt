package com.example.link.ui.screens.games

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.link.ui.components.SecondaryButton
import com.example.link.ui.theme.LinkBlue
import com.example.link.ui.theme.LinkBorder
import com.example.link.ui.theme.LinkInk
import com.example.link.ui.theme.LinkMuted
import kotlinx.coroutines.delay

private val leafColors = listOf(
    Color(0xFFF5CAA8), Color(0xFFE8CCDC), Color(0xFFC4DECC), Color(0xFFC4DCEB), Color(0xFFECE2A4), Color(0xFFDDD3F2),
)
private val leafShapes = listOf("✿" to "flor", "◆" to "rombo", "▲" to "triángulo", "●" to "círculo", "★" to "estrella", "■" to "cuadrado")

@Composable
internal fun MatchGame() {
    var board by rememberSaveable { mutableStateOf(newMatchBoard()) }
    var cursor by rememberSaveable { mutableStateOf(-1) }
    var score by rememberSaveable { mutableStateOf(0) }
    var chain by rememberSaveable { mutableStateOf(0) }
    var message by rememberSaveable { mutableStateOf("") }
    val matches = matchedCells(board)

    LaunchedEffect(board) {
        if (matches.isNotEmpty()) {
            delay(210)
            chain++
            val bonus = matches.size * chain * 10
            score += bonus
            message = if (chain == 1) "+$bonus puntos" else "¡Combinación en cadena! +$bonus puntos"
            board = dropMatchCells(board, matches)
        } else if (!hasMatchMove(board)) {
            chain = 0
            message = "Tablero renovado. Conservas tus puntos."
            board = newMatchBoard()
        }
    }

    GameStatus("$score puntos")
    Text(message.ifEmpty { "Toca una pieza y luego una de al lado." }, color = LinkMuted)
    Board(board.size, MATCH_SIZE, 4.dp) { index, modifier ->
        val (shape, name) = leafShapes[board[index]]
        val chosen = cursor == index
        val removing = index in matches
        val tint by animateColorAsState(leafColors[board[index]], label = "Pieza del tablero")
        Surface(
            onClick = {
                if (cursor == index) cursor = -1
                else if (cursor < 0 || !matchNeighbors(cursor, index)) cursor = index
                else {
                    val changed = swapMatch(board, cursor, index)
                    cursor = -1
                    if (matchedCells(changed).isNotEmpty()) {
                        chain = 0
                        board = changed
                    } else message = "Esas piezas no forman un grupo. Prueba con otras."
                }
            }, enabled = matches.isEmpty(), color = tint, shape = RoundedCornerShape(9.dp),
            border = BorderStroke(if (chosen) 3.dp else 1.dp, if (chosen) LinkBlue else LinkBorder),
            modifier = modifier.aspectRatio(1f).alpha(if (removing) .45f else 1f).semantics {
                contentDescription = "Fila ${index / MATCH_SIZE + 1}, columna ${index % MATCH_SIZE + 1}, $name"
                selected = chosen
            },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(shape, color = LinkInk, fontSize = 23.sp, modifier = Modifier.clearAndSetSemantics {})
            }
        }
    }
    SecondaryButton("Nuevo tablero", {
        board = newMatchBoard()
        score = 0
        cursor = -1
        chain = 0
        message = ""
    })
}

@Composable
internal fun BlockGame() {
    var board by rememberSaveable { mutableStateOf(emptyBlocks()) }
    var tray by rememberSaveable { mutableStateOf(newBlockTray()) }
    var cursor by rememberSaveable { mutableStateOf(-1) }
    var score by rememberSaveable { mutableStateOf(0) }
    var message by rememberSaveable { mutableStateOf("") }
    val available = tray.getOrNull(cursor)?.takeIf { it >= 0 }
    val over = !hasBlockMove(board, tray)

    GameStatus("$score puntos")
    Text(when {
        over -> "Ninguna pieza cabe en el tablero. Puedes iniciar otra partida."
        message.isNotEmpty() -> message
        available != null -> "Toca un punto marcado para colocar la pieza."
        else -> "Elige una de las piezas de abajo."
    }, color = LinkMuted)

    Board(board.size, BLOCK_SIZE, 3.dp) { index, modifier ->
        val value = board[index]
        val fits = available != null && blockFootprint(board, blockPieces[available], index) != null
        Surface(
            onClick = {
                available?.let { piece ->
                    placeBlocks(board, piece, index)?.let { placed ->
                        board = placed.board
                        score += placed.points
                        message = if (placed.lines == 0) "+${placed.points} puntos" else "Líneas completas: ${placed.lines} · +${placed.points} puntos"
                        tray = ArrayList(tray).apply { this[cursor] = -1 }.let { if (it.all { n -> n < 0 }) newBlockTray() else it }
                        cursor = -1
                    }
                }
            }, enabled = !over && fits, color = if (value == 0) Color(0xFFF2E8DC) else blockColor(value - 1),
            border = BorderStroke(1.dp, LinkBorder), shape = RoundedCornerShape(5.dp),
            modifier = modifier.aspectRatio(1f).semantics {
                contentDescription = "Fila ${index / BLOCK_SIZE + 1}, columna ${index % BLOCK_SIZE + 1}" +
                    when { fits -> ", colocar aquí"; value != 0 -> ", ocupado"; else -> ", vacío" }
            },
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (fits) Box(Modifier.size(6.dp).background(LinkBlue, RoundedCornerShape(3.dp)))
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tray.forEachIndexed { slot, piece ->
            val chosen = cursor == slot
            Surface(onClick = { cursor = slot; message = "" }, enabled = piece >= 0 && !over,
                modifier = Modifier.weight(1f).heightIn(min = 68.dp).semantics {
                    contentDescription = blockPieces.getOrNull(piece)?.label ?: "Pieza usada"
                    selected = chosen
                }, color = Color(0xFFFCF3E8), shape = RoundedCornerShape(10.dp),
                border = BorderStroke(if (chosen) 3.dp else 1.dp, if (chosen) LinkBlue else LinkBorder)) {
                Box(Modifier.padding(8.dp), contentAlignment = Alignment.Center) {
                    blockPieces.getOrNull(piece)?.let { shape ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            repeat(shape.height) { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    repeat(shape.width) { column ->
                                        Box(Modifier.size(13.dp).background(
                                            if (column to row in shape.cells) blockColor(piece) else Color.Transparent,
                                            RoundedCornerShape(3.dp),
                                        ))
                                    }
                                }
                            }
                        }
                    } ?: Text("✓", color = LinkMuted, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    SecondaryButton("Nueva partida", {
        board = emptyBlocks()
        tray = newBlockTray()
        cursor = -1
        score = 0
        message = ""
    })
}

private fun blockColor(index: Int) = leafColors[index % leafColors.size]

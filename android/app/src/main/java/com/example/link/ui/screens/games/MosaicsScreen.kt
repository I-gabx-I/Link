package com.example.link.ui.screens.games

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.link.ui.components.SecondaryButton
import com.example.link.ui.theme.LinkBlue
import com.example.link.ui.theme.LinkInk
import com.example.link.ui.theme.LinkMuted
import kotlin.math.abs

@Composable
internal fun MosaicsGame() {
    var board by rememberSaveable { mutableStateOf(newMosaics()) }
    var score by rememberSaveable { mutableStateOf(0) }
    var best by rememberSaveable { mutableStateOf(0) }
    val over = !canMoveTiles(board)
    val move: (TileDirection) -> Unit = { direction ->
        val result = moveTiles(board, direction)
        if (result.board != board) {
            board = addMosaic(result.board)
            score += result.points
            best = maxOf(best, score)
        }
    }
    val currentMove by rememberUpdatedState(move)

    GameStatus("Puntos: $score · Mejor de la sesión: $best")
    Text(if (over) "Se acabaron los movimientos. Puedes empezar de nuevo." else "Desliza el tablero o usa las flechas.", color = LinkMuted)
    Box(
        Modifier.fillMaxWidth().background(Color(0xFFDDD8D1), RoundedCornerShape(18.dp))
            .pointerInput(over) {
                if (!over) {
                    val threshold = 26.dp.toPx()
                    var delta = Offset.Zero
                    detectDragGestures(
                        onDragStart = { delta = Offset.Zero },
                        onDragEnd = {
                            if (maxOf(abs(delta.x), abs(delta.y)) >= threshold) {
                                currentMove(if (abs(delta.x) >= abs(delta.y)) {
                                    if (delta.x > 0) TileDirection.RIGHT else TileDirection.LEFT
                                } else if (delta.y > 0) TileDirection.DOWN else TileDirection.UP)
                            }
                        },
                        onDrag = { event, amount ->
                            event.consume()
                            delta += amount
                        },
                    )
                }
            }.padding(8.dp),
    ) {
        Board(16, 4) { position, modifier ->
            val value = board[position]
            val target = when (value) {
                0 -> Color(0xFFF1ECE5)
                2 -> Color(0xFFEFE3CB)
                4 -> Color(0xFFF2CCAD)
                8 -> Color(0xFFDCCDE9)
                16 -> Color(0xFFC9DEC9)
                32 -> Color(0xFFBAD5D8)
                64 -> Color(0xFFD7B7A9)
                in 128..512 -> Color(0xFFEAC177)
                else -> Color(0xFFC7D0EF)
            }
            val tint by animateColorAsState(target, label = "Mosaico")
            Surface(
                color = tint, shape = RoundedCornerShape(10.dp),
                modifier = modifier.aspectRatio(1f).clearAndSetSemantics {
                    contentDescription = "Fila ${position / 4 + 1}, columna ${position % 4 + 1}: ${if (value == 0) "vacío" else value}"
                },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(if (value == 0) "" else value.toString(), color = LinkInk,
                        fontSize = if (value > 999) 19.sp else 25.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            Triple(TileDirection.LEFT, "←", "Mover a la izquierda"), Triple(TileDirection.UP, "↑", "Mover hacia arriba"),
            Triple(TileDirection.DOWN, "↓", "Mover hacia abajo"), Triple(TileDirection.RIGHT, "→", "Mover a la derecha"),
        ).forEach { (direction, arrow, name) ->
            Surface(onClick = { move(direction) }, enabled = !over, color = Color(0xFFF3E5DC),
                modifier = Modifier.weight(1f).heightIn(min = 54.dp).semantics { contentDescription = name },
                shape = RoundedCornerShape(12.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(arrow, color = LinkBlue, fontSize = 28.sp, modifier = Modifier.clearAndSetSemantics {})
                }
            }
        }
    }
    SecondaryButton("Nueva partida", {
        board = newMosaics()
        score = 0
    })
}

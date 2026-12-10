package com.example.link.ui.screens.games

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.link.R
import com.example.link.ui.components.SecondaryButton
import com.example.link.ui.theme.LinkBlue
import com.example.link.ui.theme.LinkBlueSoft
import com.example.link.ui.theme.LinkBorder
import com.example.link.ui.theme.LinkInk
import com.example.link.ui.theme.LinkSurface

@Composable
internal fun PuzzleGame() {
    var dimension by rememberSaveable { mutableStateOf(3) }
    var board by rememberSaveable { mutableStateOf(newPuzzle()) }
    var moves by rememberSaveable { mutableStateOf(0) }
    var showPhoto by rememberSaveable { mutableStateOf(true) }
    var preview by rememberSaveable { mutableStateOf(false) }
    var lastMoved by rememberSaveable { mutableStateOf(0) }
    val solved = board == solvedPuzzle(dimension)
    val landscape = painterResource(R.drawable.guardian_puzzle_landscape)

    fun reset(size: Int) {
        dimension = size
        board = newPuzzle(size = size)
        moves = 0
        lastMoved = 0
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(3, 4).forEach { size ->
            FilterChip(dimension == size, { if (dimension != size) reset(size) }, label = { Text("$size × $size") })
        }
    }
    GameStatus(if (solved) "¡Rompecabezas completo en $moves movimientos!" else "Movimientos: $moves · Toca una pieza marcada para moverla.")
    BoxWithConstraints(
        Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(Color(0xFFEDE2D9)),
    ) {
        val step = maxWidth / dimension
        if (solved && showPhoto) {
            Image(landscape, contentDescription = "Paisaje completo con lago, montañas y un volcán",
                contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        } else {
            val gap = board.indexOf(0)
            Box(Modifier.offset(step * (gap % dimension) + 2.dp, step * (gap / dimension) + 2.dp)
                .size(step - 4.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFFD9CABE))
                .semantics { contentDescription = "Espacio vacío" }, contentAlignment = Alignment.Center) {
                Text("·", color = LinkInk, fontSize = 25.sp, modifier = Modifier.clearAndSetSemantics {})
            }
            for (number in 1 until dimension * dimension) key(dimension, number) {
                val index = board.indexOf(number)
                val movable = !solved && slideTile(board, index, dimension) != null
                val x by animateDpAsState(step * (index % dimension) + 2.dp, tween(200), label = "Columna")
                val y by animateDpAsState(step * (index / dimension) + 2.dp, tween(200), label = "Fila")
                Surface(
                    onClick = {
                        if (board != solvedPuzzle(dimension)) {
                            slideTile(board, board.indexOf(number), dimension)?.let {
                                lastMoved = number
                                board = it
                                moves++
                            }
                        }
                    }, enabled = movable,
                    modifier = Modifier.zIndex(if (lastMoved == number) 1f else 0f)
                        .offset(x, y).size(step - 4.dp).semantics {
                            contentDescription = if (movable) "Mover pieza $number" else "Pieza $number"
                        },
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(if (movable) 2.dp else 1.dp, if (movable) LinkBlue else LinkBorder),
                    color = if (movable) LinkBlueSoft else LinkSurface,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (showPhoto) {
                            Canvas(Modifier.fillMaxSize().padding(2.dp)) {
                                val frame = size
                                val original = number - 1
                                clipRect {
                                    translate(-frame.width * (original % dimension), -frame.height * (original / dimension)) {
                                        with(landscape) { draw(Size(frame.width * dimension, frame.height * dimension)) }
                                    }
                                }
                            }
                            Box(Modifier.align(Alignment.TopStart).padding(4.dp).clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF392B26)).padding(horizontal = 4.dp)) {
                                Text(number.toString(), color = Color.White, fontSize = 13.sp,
                                    modifier = Modifier.clearAndSetSemantics {})
                            }
                        } else Text(number.toString(), color = LinkInk, fontWeight = FontWeight.Bold, fontSize = 28.sp,
                            modifier = Modifier.clearAndSetSemantics {})
                    }
                }
            }
        }
    }
    SecondaryButton(if (showPhoto) "Ver imagen completa" else "Mostrar el paisaje", {
        if (showPhoto) preview = true else showPhoto = true
    })
    if (showPhoto) SecondaryButton("Jugar con números", { showPhoto = false })
    SecondaryButton("Nuevo rompecabezas", { reset(dimension) })
    if (preview) {
        AlertDialog(onDismissRequest = { preview = false }, title = { Text("Imagen completa") },
            text = { Image(landscape, "Paisaje con lago, montañas y un volcán", Modifier.fillMaxWidth().aspectRatio(1f)) },
            confirmButton = { TextButton(onClick = { preview = false }) { Text("Continuar jugando") } })
    }
}

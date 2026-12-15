package com.example.link.ui.screens.games

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.link.ui.theme.LinkBlueSoft
import com.example.link.ui.theme.LinkBorder
import com.example.link.ui.theme.LinkDangerSoft
import com.example.link.ui.theme.LinkInk
import com.example.link.ui.theme.LinkSurface

@Composable
internal fun SudokuGame() {
    val first = remember { lazy { newSudoku(extraBlanks = false) } }
    var clues by rememberSaveable { mutableStateOf(first.value.clues) }
    var solution by rememberSaveable { mutableStateOf(first.value.solution) }
    var board by rememberSaveable { mutableStateOf(ArrayList(first.value.clues)) }
    var more by rememberSaveable { mutableStateOf(false) }
    var cursor by rememberSaveable { mutableStateOf(clues.indexOf(0)) }
    var checking by rememberSaveable { mutableStateOf(false) }
    val won = board == solution
    val errors = if (checking) board.indices.count { board[it] != 0 && board[it] != solution[it] } else 0

    fun enter(value: Int) {
        if (!won && cursor in clues.indices && clues[cursor] == 0) {
            board = ArrayList(board).apply { this[cursor] = value }
            checking = false
        }
    }

    fun reset(extra: Boolean) {
        val next = newSudoku(extra)
        more = extra
        clues = next.clues
        solution = next.solution
        board = ArrayList(next.clues)
        cursor = clues.indexOf(0)
        checking = false
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(!more, { if (more) reset(false) }, label = { Text("Guiado") })
        FilterChip(more, { if (!more) reset(true) }, label = { Text("Más casillas vacías") })
    }
    GameStatus(when {
        won -> "¡Completaste el sudoku!"
        checking && errors > 0 -> "Hay $errors casillas por corregir."
        checking -> "Los números que ingresaste están bien."
        else -> "${board.count { it == 0 }} casillas vacías"
    })
    Board(9, 3, 3.dp) { block, blockModifier ->
        Box(blockModifier.background(LinkBlue, RoundedCornerShape(5.dp)).padding(1.dp)) {
            Board(9, 3, 1.dp) { cell, modifier ->
                val row = (block / 3) * 3 + cell / 3
                val column = (block % 3) * 3 + cell % 3
                val index = row * 9 + column
                val chosen = cursor == index
                val value = board[index]
                val given = clues[index] != 0
                Surface(onClick = { cursor = index }, enabled = !given && !won,
                    color = when {
                        checking && value != 0 && value != solution[index] -> LinkDangerSoft
                        chosen -> LinkBlueSoft
                        given -> Color(0xFFEFE6E0)
                        else -> LinkSurface
                    }, border = if (chosen) BorderStroke(2.dp, LinkBlue) else null,
                    modifier = modifier.aspectRatio(1f).semantics {
                        contentDescription = "Fila ${row + 1}, columna ${column + 1}: ${if (value == 0) "vacía" else value}" +
                            if (given) ", número fijo" else ""
                        selected = chosen
                    }) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(if (value == 0) "" else value.toString(), color = if (given) LinkInk else LinkBlue,
                            fontWeight = if (given || chosen) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 17.sp, modifier = Modifier.clearAndSetSemantics {})
                    }
                }
            }
        }
    }
    if (!won) {
        Board(9, 3) { index, modifier ->
            Surface(onClick = { enter(index + 1) }, color = LinkBlueSoft, shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, LinkBorder), modifier = modifier.heightIn(min = 48.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Text((index + 1).toString(), fontSize = 23.sp, fontWeight = FontWeight.Bold, color = LinkInk)
                }
            }
        }
        SecondaryButton("Siguiente casilla vacía", {
            cursor = (1..board.size).map { (cursor + it) % board.size }.firstOrNull { board[it] == 0 } ?: cursor
        })
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(onClick = { enter(0) }, color = LinkSurface, shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, LinkBorder), modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                Box(contentAlignment = Alignment.Center) { Text("Borrar", color = LinkBlue) }
            }
            Surface(onClick = { checking = true }, color = LinkBlueSoft, shape = RoundedCornerShape(8.dp),
                modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                Box(contentAlignment = Alignment.Center) { Text("Revisar", color = LinkBlue) }
            }
        }
    }
    SecondaryButton("Nuevo sudoku", { reset(more) })
}

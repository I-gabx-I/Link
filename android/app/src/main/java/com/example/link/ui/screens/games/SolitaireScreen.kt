package com.example.link.ui.screens.games

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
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
import com.example.link.ui.theme.LinkInk
import com.example.link.ui.theme.LinkMuted
import com.example.link.ui.theme.LinkSurface

private val suitSymbols = listOf("♣", "♦", "♠", "♥")
private val suitNames = listOf("tréboles", "diamantes", "picas", "corazones")
private val ranks = listOf("A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K")

private val solitaireSaver = listSaver<SolitaireBoard, Any>(
    save = { table -> listOf(table.stock, table.waste, table.hidden, table.foundations).plus(table.columns).map { ArrayList(it) } },
    restore = { slots ->
        val values = slots.map { (it as List<*>).filterIsInstance<Int>() }
        SolitaireBoard(values[0], values[1], values[2], values[3], values.drop(4))
    },
)

private fun SolitaireSource.key(): String = when (this) {
    SolitaireSource.Waste -> "w"
    is SolitaireSource.Column -> "c:$number:$index"
    is SolitaireSource.Foundation -> "f:$suit"
}

private fun sourceFor(key: String): SolitaireSource? {
    val parts = key.split(":")
    return when (parts[0]) {
        "w" -> SolitaireSource.Waste
        "c" -> SolitaireSource.Column(parts[1].toInt(), parts[2].toInt())
        "f" -> SolitaireSource.Foundation(parts[1].toInt())
        else -> null
    }
}

@Composable
internal fun SolitaireGame() {
    var board by rememberSaveable(stateSaver = solitaireSaver) { mutableStateOf(newSolitaire()) }
    var selectedKey by rememberSaveable { mutableStateOf("") }
    var moves by rememberSaveable { mutableStateOf(0) }
    var status by rememberSaveable { mutableStateOf("") }
    val source = sourceFor(selectedKey)
    val assembled = board.foundations.sumOf { if (it < 0) 0 else cardRank(it) + 1 }

    fun completeMove(next: SolitaireBoard?) {
        if (next == null) status = "Esa carta no puede ir ahí. Prueba otra columna o un palo de arriba."
        else {
            board = next
            selectedKey = ""
            moves++
            status = ""
        }
    }

    fun select(candidate: SolitaireSource) {
        selectedKey = if (candidate == source || sourceCards(board, candidate).isEmpty()) "" else candidate.key()
        status = ""
    }

    GameStatus(if (assembled == 52) "¡Completaste el solitario en $moves movimientos!" else "$assembled de 52 en su palo · $moves movimientos")
    Text(status.ifEmpty { "Toca una carta y elige su destino. En las columnas alterna colores y baja un número." }, color = LinkMuted)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val label = if (board.stock.isEmpty()) "Reciclar talón" else "Sacar carta · ${board.stock.size}"
        Surface(onClick = {
            board = drawSolitaire(board)
            selectedKey = ""
            status = ""
        }, enabled = board.stock.isNotEmpty() || board.waste.isNotEmpty(), color = LinkBlue,
            modifier = Modifier.weight(1f).heightIn(min = 58.dp), shape = RoundedCornerShape(10.dp)) {
            Box(contentAlignment = Alignment.Center) { Text(label, color = Color.White, fontWeight = FontWeight.Bold) }
        }
        SolitaireCard(board.waste.lastOrNull(), "Carta del talón", source == SolitaireSource.Waste,
            Modifier.weight(1f), enabled = board.waste.isNotEmpty(), onClick = { select(SolitaireSource.Waste) })
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        board.foundations.forEachIndexed { suit, top ->
            val candidate = SolitaireSource.Foundation(suit)
            SolitaireCard(top.takeIf { it >= 0 }, "Pilas de ${suitNames[suit]}", source == candidate, Modifier.weight(1f),
                placeholder = suitSymbols[suit], enabled = top >= 0 || source != null, onClick = {
                    if (source == null || source == candidate) select(candidate)
                    else completeMove(moveToFoundation(board, source, suit))
                })
        }
    }
    Text("Columnas · desliza de lado para ver las siete", color = LinkMuted)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        board.columns.forEachIndexed { column, cards ->
            val hidden = board.hidden[column]
            Column(Modifier.width(57.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SolitaireCard(null, "Mover a la columna ${column + 1}", false, Modifier.fillMaxWidth(),
                    placeholder = "${column + 1}", enabled = source != null,
                    onClick = { source?.let { completeMove(moveToColumn(board, it, column)) } })
                if (hidden > 0) Text("$hidden ocultas", color = LinkMuted, fontSize = 11.sp, modifier = Modifier.padding(start = 4.dp))
                cards.forEachIndexed { index, card ->
                    if (index >= hidden) {
                        val candidate = SolitaireSource.Column(column, index)
                        SolitaireCard(card, "Columna ${column + 1}", source == candidate, Modifier.fillMaxWidth(), onClick = {
                            if (source == null || source == candidate || source is SolitaireSource.Column && source.number == column) select(candidate)
                            else completeMove(moveToColumn(board, source, column))
                        })
                    }
                }
            }
        }
    }
    if (source != null) SecondaryButton("Deseleccionar carta", { selectedKey = ""; status = "" })
    SecondaryButton("Nueva partida", {
        board = newSolitaire()
        selectedKey = ""
        moves = 0
        status = ""
    })
}

@Composable
private fun SolitaireCard(
    card: Int?, label: String, chosen: Boolean, modifier: Modifier,
    enabled: Boolean = true, placeholder: String = "·", onClick: () -> Unit,
) {
    val visible = card?.let { ranks[cardRank(it)] + suitSymbols[cardSuit(it)] } ?: placeholder
    val name = card?.let { "${ranks[cardRank(it)]} de ${suitNames[cardSuit(it)]}" } ?: "Vacío"
    Surface(onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 48.dp).semantics {
        contentDescription = "$label, $name"
        selected = chosen
    }, border = BorderStroke(if (chosen) 2.dp else 1.dp, if (chosen) LinkBlue else LinkBorder),
        shape = RoundedCornerShape(8.dp), color = if (chosen) LinkBlueSoft else LinkSurface) {
        Box(Modifier.padding(4.dp), contentAlignment = Alignment.Center) {
            Text(visible, color = if (card != null && redCard(card)) Color(0xFF9C3B3A) else LinkInk,
                fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.clearAndSetSemantics {})
        }
    }
}

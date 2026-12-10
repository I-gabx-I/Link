package com.example.link.ui.screens.games

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.link.ui.components.LinkCard
import com.example.link.ui.components.PrimaryButton
import com.example.link.ui.components.SecondaryButton
import com.example.link.ui.theme.LinkBorder
import com.example.link.ui.theme.LinkInk
import com.example.link.ui.theme.LinkMuted
import com.example.link.ui.theme.LinkSurface

private const val WORD_TURNS = 7
private const val TRIVIA_ROUNDS = 5

@Composable
internal fun WordGame() {
    var index by rememberSaveable { mutableStateOf(wordClues.indices.random()) }
    var guess by rememberSaveable { mutableStateOf("") }
    var attempts by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var feedback by rememberSaveable { mutableStateOf("") }
    var hint by rememberSaveable { mutableStateOf(false) }
    val puzzle = wordClues[index]
    val won = attempts.lastOrNull() == puzzle.answer
    val finished = won || attempts.size == WORD_TURNS
    val focus = LocalFocusManager.current
    val submit: () -> Unit = {
        when {
            guess.length != 5 -> feedback = "Escribe cinco letras para probar."
            guess in attempts -> feedback = "Ya probaste esa palabra."
            guess !in knownWords -> feedback = "Esa palabra no está en el banco local. Prueba otra."
            else -> {
                attempts = ArrayList(attempts + guess)
                val marks = markGuess(guess, puzzle.answer)
                feedback = "${marks.count { it == LetterMark.EXACT }} en su lugar y ${marks.count { it == LetterMark.ELSEWHERE }} en otro lugar."
                guess = ""
                if (attempts.last() == puzzle.answer || attempts.size == WORD_TURNS) focus.clearFocus()
            }
        }
    }

    GameStatus(when {
        won -> "¡Encontraste la palabra ${puzzle.answer}!"
        finished -> "La palabra era ${puzzle.answer}."
        else -> "Intento ${attempts.size + 1} de $WORD_TURNS"
    })
    if (!finished) {
        OutlinedTextField(
            value = guess,
            onValueChange = { guess = normalizeWord(it).take(5) },
            label = { Text("Tu palabra") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
        )
        PrimaryButton("Probar palabra", submit, enabled = guess.length == 5)
    }
    if (feedback.isNotBlank() && !finished) GameStatus(feedback)
    Board(WORD_TURNS * 5, 5) { position, modifier ->
        val row = position / 5
        val column = position % 5
        val attempt = attempts.getOrNull(row)
        val letter = (attempt ?: if (row == attempts.size && !finished) guess else "").getOrNull(column)
        val mark = attempt?.let { markGuess(it, puzzle.answer)[column] }
        LetterTile(letter, mark, modifier, row == attempts.size && !finished)
    }
    Text("✓ En su lugar   ↔ En otro lugar   · No aparece", color = LinkMuted, style = MaterialTheme.typography.bodyMedium)
    if (hint && !finished) GameStatus("Pista. ${puzzle.clue}")
    if (finished) {
        PrimaryButton("Siguiente palabra", {
            index = (index + 1) % wordClues.size
            guess = ""
            attempts = arrayListOf()
            feedback = ""
            hint = false
        })
    } else if (attempts.size >= 3 && !hint) {
        SecondaryButton("Ver una pista", { hint = true })
    }
}

@Composable
private fun LetterTile(letter: Char?, mark: LetterMark?, modifier: Modifier, active: Boolean) {
    val color = when (mark) {
        LetterMark.EXACT -> Color(0xFFDCF0E6)
        LetterMark.ELSEWHERE -> Color(0xFFFFECC8)
        LetterMark.ABSENT -> Color(0xFFEEE8E5)
        null -> LinkSurface
    }
    val (symbol, state) = when (mark) {
        LetterMark.EXACT -> "✓" to "en su lugar"
        LetterMark.ELSEWHERE -> "↔" to "en otro lugar"
        LetterMark.ABSENT -> "·" to "no aparece"
        null -> "" to ""
    }
    Surface(
        color = color,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(if (active) 2.dp else 1.dp, if (active) Color(0xFF974E38) else LinkBorder),
        modifier = modifier.heightIn(min = 44.dp, max = 58.dp).aspectRatio(1.15f)
            .clearAndSetSemantics { if (letter != null) contentDescription = "$letter $state".trim() },
    ) {
        Box(Modifier.padding(3.dp), contentAlignment = Alignment.Center) {
            Text(letter?.toString().orEmpty(), color = LinkInk, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(symbol, modifier = Modifier.align(Alignment.BottomEnd), color = LinkInk, fontSize = 10.sp)
        }
    }
}

private fun triviaOrder() = ArrayList(triviaRounds.indices.shuffled().take(TRIVIA_ROUNDS))

@Composable
internal fun TriviaGame() {
    var order by rememberSaveable { mutableStateOf(triviaOrder()) }
    var index by rememberSaveable { mutableStateOf(0) }
    var score by rememberSaveable { mutableStateOf(0) }
    var reply by rememberSaveable { mutableStateOf("") }
    var feedback by rememberSaveable { mutableStateOf("") }
    var scored by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val round = order.getOrNull(index)?.let(triviaRounds::get)

    GameStatus(if (round == null) "Puntuación final: $score puntos" else "Ronda ${index + 1} de $TRIVIA_ROUNDS · $score puntos")
    if (round == null) {
        PrimaryButton("Volver a jugar", {
            order = triviaOrder()
            index = 0
            score = 0
            scored = false
            reply = ""
            feedback = ""
        })
        return
    }
    val submit: () -> Unit = {
        if (!scored && reply.isNotBlank()) {
            val points = round.points(reply)
            if (points > 0) {
                score += points
                scored = true
                feedback = if (points == 20) "¡Respuesta con bonificación! +20 puntos." else "¡Respuesta reconocida! +10 puntos."
                focus.clearFocus()
            } else feedback = "No encuentro esa respuesta en el banco. Puedes escribir otra o pasar."
        }
    }
    LinkCard {
        Text(round.prompt, style = MaterialTheme.typography.titleLarge)
        Text("Algunas respuestas tienen una bonificación.", Modifier.padding(top = 6.dp), color = LinkMuted)
    }
    if (!scored) {
        OutlinedTextField(
            value = reply, onValueChange = { reply = it.take(80) }, label = { Text("Tu respuesta") },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
        )
        PrimaryButton("Comprobar respuesta", submit, enabled = reply.isNotBlank())
    }
    if (feedback.isNotBlank()) GameStatus(feedback)
    val next: () -> Unit = {
        focus.clearFocus()
        index++
        reply = ""
        feedback = ""
        scored = false
    }
    if (scored) {
        PrimaryButton(if (index == order.lastIndex) "Ver puntuación" else "Siguiente ronda", next)
    } else SecondaryButton("Pasar esta ronda", next)
}

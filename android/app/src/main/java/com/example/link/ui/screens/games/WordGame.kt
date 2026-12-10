package com.example.link.ui.screens.games

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.link.ui.components.PrimaryButton
import com.example.link.R
import com.example.link.ui.components.SecondaryButton
import com.example.link.ui.theme.LinkBorder
import com.example.link.ui.theme.LinkInk
import com.example.link.ui.theme.LinkMuted
import com.example.link.ui.theme.LinkSurface
import kotlinx.coroutines.launch

private const val WORD_TURNS = 7

@Composable
internal fun WordGame() {
    val resources = LocalContext.current.resources
    val dictionary = remember(resources) {
        knownWords + resources.openRawResource(R.raw.guardian_spanish_words).bufferedReader().useLines { lines ->
            lines.filterNot { it.startsWith('#') || it.isBlank() }.toSet()
        }
    }
    var index by rememberSaveable { mutableStateOf(wordClues.indices.random()) }
    var spelling by rememberSaveable { mutableStateOf("") }
    val guess = normalizeWord(spelling)
    var attempts by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var feedback by rememberSaveable { mutableStateOf("") }
    var hint by rememberSaveable { mutableStateOf(false) }
    var offerLookup by rememberSaveable { mutableStateOf(false) }
    var lookingUp by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val puzzle = wordClues[index]
    val won = attempts.lastOrNull() == puzzle.answer
    val finished = won || attempts.size == WORD_TURNS
    val focus = LocalFocusManager.current
    fun record(spelling: String) {
        attempts = ArrayList(attempts + spelling)
        val marks = markGuess(spelling, puzzle.answer)
        feedback = "${marks.count { it == LetterMark.EXACT }} en su lugar y ${marks.count { it == LetterMark.ELSEWHERE }} en otro lugar."
        offerLookup = false
        if (attempts.last() == puzzle.answer || attempts.size == WORD_TURNS) focus.clearFocus()
    }
    val submit: () -> Unit = {
        if (!lookingUp) {
            when {
                guess.length != 5 -> feedback = "Escribe cinco letras para probar."
                guess in attempts -> feedback = "Ya probaste esa palabra."
                guess !in dictionary -> {
                    feedback = "Esa palabra no está en el banco local. Puedes consultarla en línea o probar otra."
                    offerLookup = true
                }
                else -> {
                    record(guess)
                    spelling = ""
                }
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
            value = spelling,
            onValueChange = {
                spelling = it.filter { letter -> letter in 'a'..'z' || letter in 'A'..'Z' || letter in "áéíóúüñÁÉÍÓÚÜÑ" }.take(5)
                offerLookup = false
            },
            label = { Text("Tu palabra") },
            singleLine = true,
            enabled = !lookingUp,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
        )
        PrimaryButton("Probar palabra", submit, enabled = guess.length == 5 && !lookingUp)
        if (offerLookup && !lookingUp) {
            SecondaryButton("Consultar y probar con Wikcionario", {
                lookingUp = true
                feedback = "Consultando esta palabra en Wikcionario…"
                scope.launch {
                    when (findSpanishWord(spelling)) {
                        SpanishLookup.FOUND -> {
                            record(guess)
                            spelling = ""
                        }
                        SpanishLookup.MISSING -> {
                            feedback = "Wikcionario no tiene una entrada en español para esa escritura."
                            offerLookup = false
                        }
                        SpanishLookup.UNAVAILABLE -> feedback = "No pude consultar Wikcionario. Puedes seguir con el banco local."
                    }
                    lookingUp = false
                }
            })
        }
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
            spelling = ""
            attempts = arrayListOf()
            feedback = ""
            hint = false
        })
    } else if (attempts.size >= 3 && !hint) {
        SecondaryButton("Ver una pista", { hint = true })
    }
    Text("Banco adicional: FrequencyWords · CC BY-SA 4.0", color = LinkMuted, style = MaterialTheme.typography.labelMedium)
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

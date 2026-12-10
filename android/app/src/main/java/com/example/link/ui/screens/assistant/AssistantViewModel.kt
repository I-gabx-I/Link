package com.example.link.ui.screens.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.link.data.AssistantReply
import com.example.link.data.GuardianRepository
import com.example.link.data.ReplyType
import com.example.link.device.DeviceActions
import com.example.link.ui.screens.games.GameDestination
import com.example.link.ui.screens.games.requestedGame
import com.example.link.voice.SpeechEngine
import com.example.link.voice.SpeechError
import com.example.link.voice.SpeechListener
import com.example.link.voice.TextSpeaker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AssistantUiState(
    val input: String = "",
    val sending: Boolean = false,
    val lastRequest: String? = null,
    val reply: AssistantReply? = null,
    // Voz
    val listening: Boolean = false,
    val heard: String = "", // texto reconocido, en vivo mientras la persona habla
    val voiceMessage: String? = null, // aviso cuando la voz no pudo funcionar
)

// Lo usan las dos formas de pedir algo: escribir y hablar. Ambas terminan en `submit`,
// así comparten el mismo envío, la misma confirmación y las mismas acciones del teléfono.
class AssistantViewModel(
    private val repository: GuardianRepository,
    private val deviceActions: DeviceActions,
    private val speech: SpeechEngine,
    private val speaker: TextSpeaker,
    private val isPaused: suspend () -> Boolean,
) : ViewModel() {

    private val _state = MutableStateFlow(AssistantUiState())
    val state: StateFlow<AssistantUiState> = _state.asStateFlow()
    private val gameEvents = Channel<GameDestination>(Channel.BUFFERED)
    internal val gameRequests = gameEvents.receiveAsFlow()

    // En el flujo de voz las respuestas se leen en voz alta solas
    private var speakReplies = false

    fun onInputChange(value: String) = _state.update { it.copy(input = value) }

    fun send() {
        val text = _state.value.input.trim()
        if (text.isEmpty()) return
        submit(text, clearInput = true)
    }

    fun confirm() = submit("sí")

    fun cancel() = submit("no")

    // ---- Voz ----

    val speechAvailable: Boolean get() = speech.isAvailable

    fun startListening() {
        if (_state.value.sending) return
        speaker.stop()
        _state.update {
            it.copy(listening = true, heard = "", voiceMessage = null, reply = null, lastRequest = null)
        }
        speech.startListening(object : SpeechListener {
            override fun onPartial(text: String) = _state.update { it.copy(heard = text) }

            override fun onFinal(text: String) {
                _state.update { it.copy(listening = false, heard = text) }
                speakReplies = true
                submit(text)
            }

            override fun onError(error: SpeechError) {
                _state.update { it.copy(listening = false, voiceMessage = messageFor(error)) }
            }
        })
    }

    // La persona terminó de hablar: el motor entrega lo que alcanzó a oír
    fun stopListening() {
        if (_state.value.listening) speech.stopListening()
    }

    // Botón "Escuchar" de la tarjeta de respuesta
    fun speak(reply: AssistantReply) {
        speaker.speak(spokenText(reply)) {
            _state.update {
                it.copy(voiceMessage = "No encuentro una voz en español en este teléfono para leerte la respuesta.")
            }
        }
    }

    fun stopSpeaking() = speaker.stop()

    // Mensaje del permiso de micrófono denegado: lo muestra la pantalla de voz
    fun onMicrophoneDenied() = _state.update { it.copy(voiceMessage = messageFor(SpeechError.NO_PERMISSION)) }

    private fun messageFor(error: SpeechError) = when (error) {
        SpeechError.NO_PERMISSION -> "Sin permiso de micrófono no puedo escucharte. Puedes activarlo o escribir tu solicitud."
        SpeechError.NOT_AVAILABLE -> "Este teléfono no tiene reconocimiento de voz. Puedes escribir tu solicitud."
        SpeechError.NO_SPEECH -> "No te escuché bien. Toca \"Hablar de nuevo\" e inténtalo otra vez."
        SpeechError.NETWORK -> "El reconocimiento de voz necesita conexión a internet. Revisa tu conexión e intenta de nuevo."
        SpeechError.BUSY -> "El micrófono está ocupado. Espera un momento e intenta de nuevo."
        SpeechError.OTHER -> "No pude escucharte. Intenta de nuevo o escribe tu solicitud."
    }

    // Lo que se lee en voz alta: en una confirmación, el resumen y la pregunta
    private fun spokenText(reply: AssistantReply) = when (reply.type) {
        ReplyType.CONFIRMATION -> "¿Confirmas esta acción? ${reply.summary ?: reply.reply}"
        else -> reply.reply
    }

    // La persona tocó un PDF de "¿Es alguno de estos?": se lee con la misma pregunta de antes
    fun pickDocument(name: String) {
        val current = _state.value
        val question = current.reply?.params?.get("question").orEmpty()
        if (current.sending) return
        _state.update { it.copy(sending = true, reply = AssistantReply(ReplyType.DEVICE_ACTION, "Buscando el documento…")) }
        viewModelScope.launch {
            val reply = deviceActions.documentByName(name, question)
            _state.update { it.copy(sending = false, reply = reply) }
            if (speakReplies) speak(reply)
        }
    }

    // ---- Envío (común a escribir y hablar) ----

    private fun submit(message: String, clearInput: Boolean = false) {
        if (_state.value.sending) return
        val game = requestedGame(message)
        val previousRequest = _state.value.lastRequest
        _state.update {
            it.copy(
                sending = true,
                lastRequest = message,
                input = if (clearInput) "" else it.input,
            )
        }
        viewModelScope.launch {
            // En pausa no se abre el juego: el mensaje sigue al servidor, que responde que está en pausa
            if (game != null && !isPaused()) {
                _state.update { it.copy(sending = false, lastRequest = previousRequest) }
                speaker.stop()
                gameEvents.send(game)
                return@launch
            }
            var reply = repository.sendMessage(message)
            if (reply.type == ReplyType.DEVICE_ACTION) {
                // Se muestra el aviso ("Buscando el documento…") mientras el teléfono trabaja
                _state.update { it.copy(reply = reply) }
                reply = deviceActions.run(reply)
            }
            _state.update { it.copy(sending = false, reply = reply) }
            if (speakReplies) speak(reply)
        }
    }

    // Se llama al salir de la pantalla: libera el micrófono y el motor de voz
    override fun onCleared() {
        speech.destroy()
        speaker.shutdown()
    }
}

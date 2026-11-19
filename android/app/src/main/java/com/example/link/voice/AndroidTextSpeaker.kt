package com.example.link.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

// Lee texto en voz alta con TextToSpeech, en español. El motor se crea la primera vez que se
// necesita y se libera con shutdown() al salir de la pantalla.
class AndroidTextSpeaker(context: Context) : TextSpeaker {

    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var ready = false
    private var failed = false
    private var pendingText: String? = null
    private var onUnavailable: () -> Unit = {}

    override fun speak(text: String, onUnavailable: () -> Unit) {
        this.onUnavailable = onUnavailable
        if (failed) {
            onUnavailable()
            return
        }
        pendingText = text
        val engine = tts
        if (engine == null) {
            // La inicialización es asíncrona: el texto queda pendiente hasta que el motor esté listo
            tts = TextToSpeech(appContext) { status -> onInit(status) }
        } else if (ready) {
            speakPending(engine)
        }
    }

    override fun stop() {
        pendingText = null
        tts?.stop()
    }

    override fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        ready = false
    }

    private fun onInit(status: Int) {
        val engine = tts ?: return
        val languageOk = status == TextToSpeech.SUCCESS && CANDIDATE_LANGUAGES.any { tag ->
            val result = engine.setLanguage(Locale.forLanguageTag(tag))
            result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED
        }
        if (languageOk) {
            ready = true
            speakPending(engine)
        } else {
            failed = true
            pendingText = null
            onUnavailable()
        }
    }

    private fun speakPending(engine: TextToSpeech) {
        val text = pendingText ?: return
        pendingText = null
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "link-reply")
    }

    companion object {
        // Del español más cercano a Guatemala al más general
        private val CANDIDATE_LANGUAGES = listOf("es-GT", "es-419", "es-MX", "es-US", "es-ES", "es")
    }
}

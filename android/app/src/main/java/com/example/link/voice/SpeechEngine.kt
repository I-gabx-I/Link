package com.example.link.voice

// Reconocimiento de voz detrás de una interfaz: las pantallas y el ViewModel solo conocen
// SpeechEngine. Hoy lo implementa AndroidSpeechEngine (SpeechRecognizer del teléfono); más
// adelante se puede cambiar por una implementación con Gemini (tokens efímeros o Firebase AI
// Logic) sin tocar las pantallas. No se usa la API de Gemini directo desde la app: la llave
// no puede ir dentro del APK.
interface SpeechEngine {
    // false si el teléfono no trae ningún servicio de reconocimiento de voz
    val isAvailable: Boolean

    fun startListening(listener: SpeechListener)

    // Pide cerrar la escucha; el motor todavía entrega el resultado final de lo que alcanzó a oír
    fun stopListening()

    // Libera el motor. No se puede volver a usar después.
    fun destroy()
}

interface SpeechListener {
    // El micrófono ya está abierto: se puede hablar
    fun onReady() {}

    // Texto parcial, se actualiza en vivo mientras la persona habla
    fun onPartial(text: String)

    // Texto final: terminó de hablar
    fun onFinal(text: String)

    fun onError(error: SpeechError)
}

enum class SpeechError {
    NO_PERMISSION, // falta el permiso de micrófono
    NOT_AVAILABLE, // no hay servicio de reconocimiento de voz
    NO_SPEECH,     // no se oyó nada o no se entendió
    NETWORK,       // el reconocimiento necesita internet y no hay
    BUSY,          // el motor está ocupado
    OTHER,
}

// Voz de salida: lee las respuestas en voz alta.
interface TextSpeaker {
    // `onUnavailable` se llama si el teléfono no puede hablar en español
    fun speak(text: String, onUnavailable: () -> Unit)

    fun stop()

    // Libera el motor de voz
    fun shutdown()
}

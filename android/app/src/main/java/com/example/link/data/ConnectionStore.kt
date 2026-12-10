package com.example.link.data

import android.content.Context
import java.util.UUID

class ConnectionStore(context: Context) {
    private val prefs = context.getSharedPreferences("guardian_connection", Context.MODE_PRIVATE)

    val installId: String
        get() = prefs.getString(KEY_INSTALL_ID, null)
            ?: UUID.randomUUID().toString().also { prefs.edit().putString(KEY_INSTALL_ID, it).apply() }

    var baseUrl: String
        get() = prefs.getString(KEY_BASE_URL, null) ?: DEFAULT_BASE_URL
        set(value) = prefs.edit().putString(KEY_BASE_URL, value.trim()).apply()

    // Copia local de "setup_completed" del servidor: permite abrir el panel sin conexión
    var setupCompleted: Boolean
        get() = prefs.getBoolean(KEY_SETUP_COMPLETED, false)
        set(value) = prefs.edit().putBoolean(KEY_SETUP_COMPLETED, value).apply()

    // Copia local de "usage_mode": sin conexión decide si se abre la pantalla de uso o el panel
    var personalMode: Boolean
        get() = prefs.getBoolean(KEY_PERSONAL_MODE, false)
        set(value) = prefs.edit().putBoolean(KEY_PERSONAL_MODE, value).apply()

    // Última pausa conocida: sin conexión, el asistente la respeta igual
    var assistantPaused: Boolean
        get() = prefs.getBoolean(KEY_ASSISTANT_PAUSED, false)
        set(value) = prefs.edit().putBoolean(KEY_ASSISTANT_PAUSED, value).apply()

    companion object {
        private const val KEY_INSTALL_ID = "install_id"
        private const val KEY_SETUP_COMPLETED = "setup_completed"
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_PERSONAL_MODE = "personal_mode"
        private const val KEY_ASSISTANT_PAUSED = "assistant_paused"
        const val DEFAULT_BASE_URL = "http://127.0.0.1:8000"
    }
}
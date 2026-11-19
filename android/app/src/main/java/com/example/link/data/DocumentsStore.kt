package com.example.link.data

import android.content.Context

enum class DocumentAccessMode { FOLDER, ALL_FILES }

// Preferencias de "Configuración → Documentos". Mismo patrón que ConnectionStore.
class DocumentsStore(context: Context) {
    private val prefs = context.getSharedPreferences("guardian_documents", Context.MODE_PRIVATE)

    // Desactivado por defecto: la IA no lee nada hasta que la persona lo permita.
    var consent: Boolean
        get() = prefs.getBoolean(KEY_CONSENT, false)
        set(value) = prefs.edit().putBoolean(KEY_CONSENT, value).apply()

    var mode: DocumentAccessMode
        get() = if (prefs.getString(KEY_MODE, null) == DocumentAccessMode.ALL_FILES.name)
            DocumentAccessMode.ALL_FILES else DocumentAccessMode.FOLDER
        set(value) = prefs.edit().putString(KEY_MODE, value.name).apply()

    // URI de la carpeta elegida (ACTION_OPEN_DOCUMENT_TREE), con permiso persistente.
    var folderUri: String?
        get() = prefs.getString(KEY_FOLDER_URI, null)
        set(value) = prefs.edit().putString(KEY_FOLDER_URI, value).apply()

    companion object {
        private const val KEY_CONSENT = "consent"
        private const val KEY_MODE = "mode"
        private const val KEY_FOLDER_URI = "folder_uri"
    }
}

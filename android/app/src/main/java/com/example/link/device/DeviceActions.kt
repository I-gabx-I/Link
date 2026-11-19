package com.example.link.device

import android.content.Context
import com.example.link.data.AssistantReply
import com.example.link.data.DocumentAccessMode
import com.example.link.data.DocumentFinder
import com.example.link.data.DocumentsStore
import com.example.link.data.GuardianRepository
import com.example.link.data.ReplyType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Ejecuta en el teléfono lo que el backend pide con `device_action`.
// El backend decide qué hacer; la app lo hace. La red sigue pasando por GuardianRepository.
class DeviceActions(
    private val context: Context,
    private val documents: DocumentsStore,
    private val repository: GuardianRepository,
) {
    private val finder = DocumentFinder(context)

    suspend fun run(reply: AssistantReply): AssistantReply =
        when (reply.action) {
            "document_query" -> documentQuery(reply.params["query"].orEmpty(), reply.params["question"].orEmpty())
            else -> AssistantReply(ReplyType.INFO, "Todavía no sé hacer eso en el teléfono.")
        }

    private suspend fun documentQuery(query: String, question: String): AssistantReply {
        if (!documents.consent) {
            return AssistantReply(
                ReplyType.INFO,
                "Para leer tus documentos, primero actívalo en Configuración → Documentos."
            )
        }
        if (documents.mode == DocumentAccessMode.FOLDER && documents.folderUri == null) {
            return AssistantReply(ReplyType.INFO, "Primero elige una carpeta en Configuración → Documentos.")
        }
        if (documents.mode == DocumentAccessMode.ALL_FILES && !DocumentFinder.hasAllFilesAccess()) {
            return AssistantReply(
                ReplyType.INFO,
                "Falta el permiso de \"Todos los archivos\". Actívalo en Configuración → Documentos."
            )
        }

        // Buscar y leer el archivo es trabajo de disco: fuera del hilo principal
        val found = withContext(Dispatchers.IO) { finder.find(query, documents.mode, documents.folderUri) }
            ?: return AssistantReply(ReplyType.INFO, "No encontré un PDF llamado \"$query\".")

        if (found.sizeBytes > MAX_PDF_BYTES) return tooBig()
        val bytes = withContext(Dispatchers.IO) { runCatching { found.readUpTo(MAX_PDF_BYTES) }.getOrNull() }
            ?: return AssistantReply(ReplyType.ERROR, "No pude abrir el PDF \"${found.name}\". Intenta de nuevo.")
        if (bytes.size > MAX_PDF_BYTES) return tooBig()

        return repository.sendDocument(question.ifBlank { "Haz un resumen breve" }, found.name, bytes)
    }

    private fun tooBig() = AssistantReply(
        ReplyType.ERROR,
        "Ese PDF es muy grande; puedo leer documentos de hasta 10 MB."
    )

    companion object {
        const val MAX_PDF_BYTES = 10 * 1024 * 1024
    }
}

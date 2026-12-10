package com.example.link.device

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.provider.MediaStore
import com.example.link.data.AssistantReply
import com.example.link.data.DocumentAccessMode
import com.example.link.data.DocumentFinder
import com.example.link.data.DocumentMatcher
import com.example.link.data.FoundDocument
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
    private val returnShortcut: ReturnShortcut,
) {
    private val finder = DocumentFinder(context)

    suspend fun run(reply: AssistantReply): AssistantReply =
        when (reply.action) {
            "document_query" -> documentQuery(reply.params["query"].orEmpty(), reply.params["question"].orEmpty())
            "flashlight" -> flashlight(turnOn = reply.params["state"].orEmpty().lowercase() == "on")
            "camera_open" -> openCamera()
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

        // Recorrer carpetas y leer el archivo es trabajo de disco: fuera del hilo principal
        val pdfs = withContext(Dispatchers.IO) { finder.list(documents.mode, documents.folderUri) }
        if (pdfs.isEmpty()) {
            return AssistantReply(
                ReplyType.INFO,
                "No encontré ningún PDF en ${if (documents.mode == DocumentAccessMode.FOLDER) "la carpeta que elegiste" else "el teléfono"}."
            )
        }
        val finalQuestion = question.ifBlank { "Haz un resumen breve" }

        // 1) Búsqueda local tolerante   2) si no hay una coincidencia clara, el asistente elige entre los NOMBRES
        // 3) si tampoco, se le ofrecen a la persona los más recientes
        val found = DocumentMatcher.pickClear(query, pdfs) { it.name }
            ?: askAssistantToPick(query, pdfs)
            ?: return notFound(query, finalQuestion, pdfs)
        return readAndAsk(found, finalQuestion)
    }

    // La persona tocó uno de los PDF sugeridos ("¿Es alguno de estos?"): sigue el flujo normal con la misma pregunta
    suspend fun documentByName(name: String, question: String): AssistantReply {
        val pdfs = withContext(Dispatchers.IO) { finder.list(documents.mode, documents.folderUri) }
        val found = pdfs.firstOrNull { it.name == name }
            ?: return AssistantReply(ReplyType.INFO, "Ya no encuentro el PDF \"$name\". Intenta de nuevo.")
        return readAndAsk(found, question.ifBlank { "Haz un resumen breve" })
    }

    // Solo viaja la lista de NOMBRES (los 50 más recientes), nunca el contenido de ningún archivo.
    // Si el servicio no responde, no es un error: se sigue con las sugerencias.
    private suspend fun askAssistantToPick(query: String, pdfs: List<FoundDocument>): FoundDocument? {
        val names = pdfs.map { it.name }.distinct().take(MAX_NAMES_TO_ASSISTANT)
        val reply = repository.matchDocument(query, names)
        val chosen = reply.match ?: return null
        return pdfs.firstOrNull { it.name == chosen }
    }

    private fun notFound(query: String, question: String, pdfs: List<FoundDocument>) = AssistantReply(
        ReplyType.INFO,
        "No encontré un PDF llamado \"$query\". ¿Es alguno de estos?",
        params = mapOf("question" to question),
        suggestions = pdfs.map { it.name }.distinct().take(MAX_SUGGESTIONS),
    )

    private suspend fun readAndAsk(found: FoundDocument, question: String): AssistantReply {
        if (found.sizeBytes > MAX_PDF_BYTES) return tooBig()
        val bytes = withContext(Dispatchers.IO) { runCatching { found.readUpTo(MAX_PDF_BYTES) }.getOrNull() }
            ?: return AssistantReply(ReplyType.ERROR, "No pude abrir el PDF \"${found.name}\". Intenta de nuevo.")
        if (bytes.size > MAX_PDF_BYTES) return tooBig()

        return repository.sendDocument(question, found.name, bytes)
    }

    // Linterna: se usa la primera cámara que tenga flash. No pide ningún permiso.
    private fun flashlight(turnOn: Boolean): AssistantReply {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        return try {
            val cameraId = manager.cameraIdList.firstOrNull {
                manager.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return AssistantReply(ReplyType.INFO, "Este teléfono no tiene linterna.")
            manager.setTorchMode(cameraId, turnOn)
            AssistantReply(ReplyType.RESULT, if (turnOn) "Linterna encendida." else "Linterna apagada.")
        } catch (e: CameraAccessException) {
            AssistantReply(ReplyType.ERROR, "No pude usar la linterna ahora. Cierra la cámara si la tienes abierta e intenta de nuevo.")
        }
    }

    // Cámara: abre la app de cámara del sistema para tomar una foto (no lee la imagen).
    private fun openCamera(): AssistantReply {
        val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            returnShortcut.launchExternal { context.startActivity(intent) }
            AssistantReply(ReplyType.RESULT, "Abrí la cámara.")
        } catch (e: ActivityNotFoundException) {
            AssistantReply(ReplyType.INFO, "No encontré una app de cámara en este teléfono.")
        }
    }

    private fun tooBig() = AssistantReply(
        ReplyType.ERROR,
        "Ese PDF es muy grande; puedo leer documentos de hasta 10 MB."
    )

    companion object {
        const val MAX_PDF_BYTES = 10 * 1024 * 1024
        private const val MAX_NAMES_TO_ASSISTANT = 50
        private const val MAX_SUGGESTIONS = 5
    }
}

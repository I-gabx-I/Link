package com.example.link.data

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream

class FoundDocument(
    val name: String,
    val sizeBytes: Long, // -1 si el sistema no lo informa
    val lastModified: Long,
    private val open: () -> InputStream?,
) {
    // Lee como máximo `limit` + 1 bytes: así se sabe si el archivo se pasó sin cargarlo entero en memoria.
    fun readUpTo(limit: Int): ByteArray? = open()?.use { input ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (out.size() <= limit) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
        }
        out.toByteArray()
    }
}

// Lista los PDF del alcance autorizado, del más reciente al más antiguo. No usa librerías extra:
// DocumentsContract para una carpeta elegida por la persona, o File si concedió "Todos los archivos".
//
// Alcance de cada modo (con tope de profundidad y de archivos, ver MAX_DEPTH y MAX_ENTRIES):
// - "Una carpeta": esa carpeta y todas sus subcarpetas. Nada fuera de ella.
// - "Todos los archivos": todo el almacenamiento compartido (Download, Documents, DCIM...), y de
//   Android/ solo Android/media (ahí está la carpeta de documentos de WhatsApp en teléfonos nuevos).
//   Android/data y Android/obb no se leen: son datos privados de otras apps.
class DocumentFinder(private val context: Context) {

    fun list(mode: DocumentAccessMode, folderUri: String?): List<FoundDocument> {
        val all = when (mode) {
            DocumentAccessMode.FOLDER -> folderUri?.let { listTree(Uri.parse(it)) } ?: emptyList()
            DocumentAccessMode.ALL_FILES -> listAllFiles()
        }
        return all.sortedByDescending { it.lastModified }
    }

    private fun listTree(treeUri: Uri): List<FoundDocument> {
        val resolver = context.contentResolver
        val columns = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE,
        )
        val found = mutableListOf<FoundDocument>()
        var visited = 0
        // Cada carpeta pendiente lleva su profundidad (la raíz es 0)
        val pendingFolders = ArrayDeque<Pair<String, Int>>()
        pendingFolders.add(DocumentsContract.getTreeDocumentId(treeUri) to 0)

        while (pendingFolders.isNotEmpty() && visited < MAX_ENTRIES) {
            val (folderId, depth) = pendingFolders.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, folderId)
            val cursor = runCatching { resolver.query(childrenUri, columns, null, null, null) }.getOrNull() ?: continue
            cursor.use {
                while (it.moveToNext() && visited < MAX_ENTRIES) {
                    visited++
                    val id = it.getString(0)
                    val name = it.getString(1) ?: continue
                    val mime = it.getString(2)
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (depth < MAX_DEPTH) pendingFolders.add(id to depth + 1)
                    } else if (isPdf(name, mime)) {
                        val modified = if (it.isNull(3)) 0L else it.getLong(3)
                        val size = if (it.isNull(4)) -1L else it.getLong(4)
                        val documentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                        found += FoundDocument(name, size, modified) { resolver.openInputStream(documentUri) }
                    }
                }
            }
        }
        return found
    }

    private fun listAllFiles(): List<FoundDocument> {
        if (!hasAllFilesAccess()) return emptyList()
        val root = Environment.getExternalStorageDirectory()
        return root.walkTopDown()
            .maxDepth(MAX_DEPTH)
            // Android/data y Android/obb son privados de otras apps; Android/media sí se puede leer
            .onEnter { it.parentFile?.name != "Android" || it.name == "media" }
            .take(MAX_ENTRIES)
            .filter { it.isFile && isPdf(it.name, null) }
            .map { it.toFoundDocument() }
            .toList()
    }

    private fun File.toFoundDocument() = FoundDocument(name, length(), lastModified()) { inputStream() }

    private fun isPdf(name: String, mime: String?) =
        mime == "application/pdf" || name.endsWith(".pdf", ignoreCase = true)

    companion object {
        private const val MAX_ENTRIES = 20_000 // tope para no recorrer el teléfono entero sin fin
        private const val MAX_DEPTH = 8

        // MANAGE_EXTERNAL_STORAGE solo existe desde Android 11 (API 30).
        fun allFilesAvailable() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

        fun hasAllFilesAccess() = allFilesAvailable() && Environment.isExternalStorageManager()
    }
}

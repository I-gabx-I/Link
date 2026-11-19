package com.example.link.data

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.text.Normalizer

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

// Busca PDF por nombre en el teléfono. No usa librerías extra: DocumentsContract para una carpeta
// elegida por la persona, o File si concedió "Todos los archivos".
class DocumentFinder(private val context: Context) {

    fun find(query: String, mode: DocumentAccessMode, folderUri: String?): FoundDocument? {
        val wanted = normalize(query)
        if (wanted.isEmpty()) return null
        return when (mode) {
            DocumentAccessMode.FOLDER -> folderUri?.let { searchTree(Uri.parse(it), wanted) }
            DocumentAccessMode.ALL_FILES -> searchAllFiles(wanted)
        }
    }

    private fun searchTree(treeUri: Uri, wanted: String): FoundDocument? {
        val resolver = context.contentResolver
        val columns = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE,
        )
        var best: FoundDocument? = null
        var visited = 0
        val pendingFolders = ArrayDeque<String>()
        pendingFolders.add(DocumentsContract.getTreeDocumentId(treeUri))

        while (pendingFolders.isNotEmpty() && visited < MAX_ENTRIES) {
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, pendingFolders.removeFirst())
            val cursor = runCatching { resolver.query(childrenUri, columns, null, null, null) }.getOrNull() ?: continue
            cursor.use {
                while (it.moveToNext() && visited < MAX_ENTRIES) {
                    visited++
                    val id = it.getString(0)
                    val name = it.getString(1) ?: continue
                    val mime = it.getString(2)
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        pendingFolders.add(id)
                    } else if (isPdf(name, mime) && normalize(name).contains(wanted)) {
                        val modified = if (it.isNull(3)) 0L else it.getLong(3)
                        val current = best
                        if (current == null || modified > current.lastModified) {
                            val documentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                            val size = if (it.isNull(4)) -1L else it.getLong(4)
                            best = FoundDocument(name, size, modified) { resolver.openInputStream(documentUri) }
                        }
                    }
                }
            }
        }
        return best
    }

    private fun searchAllFiles(wanted: String): FoundDocument? {
        if (!hasAllFilesAccess()) return null
        val root = Environment.getExternalStorageDirectory()
        val best = root.walkTopDown()
            .maxDepth(MAX_DEPTH)
            .onEnter { it.name != "Android" } // datos privados de otras apps: no se pueden leer
            .take(MAX_ENTRIES)
            .filter { it.isFile && isPdf(it.name, null) && normalize(it.name).contains(wanted) }
            .maxByOrNull { it.lastModified() }
            ?: return null
        return best.toFoundDocument()
    }

    private fun File.toFoundDocument() = FoundDocument(name, length(), lastModified()) { inputStream() }

    private fun isPdf(name: String, mime: String?) =
        mime == "application/pdf" || name.endsWith(".pdf", ignoreCase = true)

    // Minúsculas y sin tildes, para que "póliza" y "poliza" coincidan.
    private fun normalize(text: String): String =
        Normalizer.normalize(text.trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase()

    companion object {
        private const val MAX_ENTRIES = 20_000 // tope para no recorrer el teléfono entero sin fin
        private const val MAX_DEPTH = 8

        // MANAGE_EXTERNAL_STORAGE solo existe desde Android 11 (API 30).
        fun allFilesAvailable() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

        fun hasAllFilesAccess() = allFilesAvailable() && Environment.isExternalStorageManager()
    }
}

package com.example.link.ui.screens.documents

import android.net.Uri
import androidx.lifecycle.ViewModel
import com.example.link.data.DocumentAccessMode
import com.example.link.data.DocumentFinder
import com.example.link.data.DocumentsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class DocumentsUiState(
    val consent: Boolean = false,
    val mode: DocumentAccessMode = DocumentAccessMode.FOLDER,
    val folderName: String? = null,
    val allFilesAvailable: Boolean = false,
    val allFilesGranted: Boolean = false,
)

class DocumentsViewModel(private val store: DocumentsStore) : ViewModel() {

    private val _state = MutableStateFlow(readState())
    val state: StateFlow<DocumentsUiState> = _state.asStateFlow()

    private fun readState() = DocumentsUiState(
        consent = store.consent,
        mode = store.mode,
        folderName = store.folderUri?.let { folderLabel(it) },
        allFilesAvailable = DocumentFinder.allFilesAvailable(),
        allFilesGranted = DocumentFinder.hasAllFilesAccess(),
    )

    fun onConsentChange(value: Boolean) {
        store.consent = value
        _state.update { it.copy(consent = value) }
    }

    fun onModeChange(mode: DocumentAccessMode) {
        store.mode = mode
        _state.update { it.copy(mode = mode) }
    }

    fun onFolderPicked(uri: Uri) {
        store.folderUri = uri.toString()
        _state.update { it.copy(folderName = folderLabel(uri.toString())) }
    }

    // Se llama al volver de la pantalla de permisos del sistema, para reflejar si se concedió.
    fun refresh() = _state.update { readState() }

    // "primary:Download/Seguros" -> "Download/Seguros"
    private fun folderLabel(uri: String) = Uri.parse(uri).lastPathSegment?.substringAfter(':') ?: uri
}

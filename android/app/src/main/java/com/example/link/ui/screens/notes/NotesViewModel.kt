package com.example.link.ui.screens.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import com.example.link.data.GuardianRepository
import com.example.link.data.ReplyType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NotesUiState(
    val loading: Boolean = true,
    val notes: List<String> = emptyList(),
    // Aviso cuando no hay notas o no se pudieron cargar
    val message: String? = null,
    val connectionError: Boolean = false,
)

class NotesViewModel(private val repository: GuardianRepository) : ViewModel() {

    private val _state = MutableStateFlow(NotesUiState())
    val state: StateFlow<NotesUiState> = _state.asStateFlow()

    private var loadJob: Job? = null

    init {
        load()
    }

    // Le pide al asistente la herramienta note_list (la misma ruta que usa el chat) y separa la lista.
    fun load() {
        if (loadJob?.isActive == true) return // ya se está cargando
        _state.update { it.copy(loading = true, message = null) }
        loadJob = viewModelScope.launch {
            val reply = repository.sendMessage("Muéstrame mis notas")
            val notes = if (reply.type == ReplyType.RESULT) {
                reply.reply.lines().filter { it.startsWith("- ") }.map { it.removePrefix("- ").trim() }
            } else emptyList()
            _state.update {
                it.copy(
                    loading = false,
                    notes = notes,
                    message = if (notes.isEmpty()) reply.reply.ifBlank { "No pude cargar tus notas." } else null,
                    connectionError = reply.connectionError,
                )
            }
        }
    }
}

package com.example.link.ui.screens.connection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.link.data.ConnectionStore
import com.example.link.data.GuardianRepository
import java.net.URI
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ConnectionUiState(
    val baseUrl: String = "",
    val checking: Boolean = false,
    val status: String? = null,
    val saved: Boolean = false, // se guardó una dirección que responde
)

class ConnectionViewModel(
    private val store: ConnectionStore,
    private val repository: GuardianRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ConnectionUiState(baseUrl = store.baseUrl))
    val state: StateFlow<ConnectionUiState> = _state.asStateFlow()

    fun onBaseUrlChange(value: String) = _state.update { it.copy(baseUrl = value, status = null, saved = false) }

    fun saveAndCheck() {
        val current = _state.value
        if (current.checking) return
        val address = current.baseUrl.trim().trimEnd('/')
        val uri = runCatching { URI(address) }.getOrNull()
        if (uri?.scheme?.lowercase() !in listOf("https", "http") || uri?.host == null ||
            uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null
        ) {
            _state.update { it.copy(saved = false, status = "Escribe la dirección completa del backend, por ejemplo, el enlace HTTPS de Cloudflare.") }
            return
        }
        _state.update { it.copy(checking = true, status = null) }
        viewModelScope.launch {
            val error = repository.checkAccess(address)
            if (error == null) store.baseUrl = address
            _state.update {
                it.copy(
                    checking = false,
                    saved = error == null,
                    status = error ?: "Conexión lista. Se comprobó el acceso al asistente."
                )
            }
        }
    }
}

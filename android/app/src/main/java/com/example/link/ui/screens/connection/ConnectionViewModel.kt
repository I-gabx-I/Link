package com.example.link.ui.screens.connection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.link.data.ConfigResult
import com.example.link.data.ConnectionStore
import com.example.link.data.GuardianRepository
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ConnectionUiState(
    val baseUrl: String = "",
    val newSecret: String = "",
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
    fun onSecretChange(value: String) = _state.update { it.copy(newSecret = value, status = null, saved = false) }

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
        val newSecret = current.newSecret.trim()
        _state.update { it.copy(checking = true, status = null) }
        viewModelScope.launch {
            if (!repository.checkHealth(address)) {
                finish(false, "No pude llegar al Gateway de GUARDIAN. Revisa el enlace y que el backend esté encendido.")
                return@launch
            }
            val secret = withContext(Dispatchers.IO) { newSecret.ifBlank { store.appSecret } }
            if (secret.isBlank()) {
                finish(false, "El Gateway responde. Ingresa la clave de conexión para comprobar el acceso.")
                return@launch
            }
            when (val result = repository.getConfig(address, secret)) {
                is ConfigResult.Success -> {
                    val stored = withContext(Dispatchers.IO) {
                        runCatching { store.saveConnection(address, newSecret) }.isSuccess
                    }
                    val status = if (stored) {
                        "Conexión lista. Se comprobó el acceso al asistente."
                    } else {
                        "El asistente respondió, pero no pude guardar la conexión en este teléfono."
                    }
                    finish(stored, status)
                }
                is ConfigResult.Invalid -> finish(false, result.message)
                is ConfigResult.Failure -> finish(false, result.message)
            }
        }
    }

    private fun finish(saved: Boolean, status: String) {
        _state.update {
            it.copy(
                checking = false,
                saved = saved,
                status = status,
                newSecret = if (saved) "" else it.newSecret,
            )
        }
    }
}

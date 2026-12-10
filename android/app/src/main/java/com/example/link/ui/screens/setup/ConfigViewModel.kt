package com.example.link.ui.screens.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.link.data.CaregiverConfig
import com.example.link.data.ConfigResult
import com.example.link.data.ConnectionStore
import com.example.link.data.GuardianRepository
import com.example.link.data.ProfileConfig
import com.example.link.data.ServiceConfig
import com.example.link.data.ServiceUpdate
import com.example.link.data.USAGE_CAREGIVER
import com.example.link.data.USAGE_PERSONAL
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ConfigPhase { Loading, Ready, LoadFailed }

// A qué pantalla hay que volver cuando el servidor rechaza datos
enum class ConfigErrorTarget { SeniorData, Apps }

data class ConfigUiState(
    val phase: ConfigPhase = ConfigPhase.Loading,
    val loadError: String? = null,
    val connectionError: Boolean = false, // el último fallo fue de conexión: ofrecer "Revisar conexión"
    val forSelf: Boolean = false, // "Para mí": los textos hablan en primera persona
    val seniorName: String = "",
    val preferredName: String = "",
    val setupCompleted: Boolean = false,
    val services: List<ServiceConfig> = emptyList(), // el borrador que edita la persona
    val contactsImported: Int = 0,
    val saving: Boolean = false,
    val saveError: String? = null,
    val serverErrors: Map<String, String> = emptyMap(),
    val avisos: List<String> = emptyList(),
    val paused: Boolean = false,
    val pauseSaving: Boolean = false,
    val pauseError: String? = null,
) {
    // Los mismos errores que valida el servidor, para mostrarlos debajo del campo
    val seniorNameError: String? get() = serverErrors["senior_name"] ?: validateSeniorName(seniorName)
    val preferredNameError: String? get() = serverErrors["preferred_name"] ?: validatePreferredName(preferredName, forSelf)
    val dataHasErrors: Boolean get() = seniorNameError != null || preferredNameError != null

    // Cómo se le llama en los textos: el nombre preferido, o el completo si no hay
    val callName: String get() = preferredName.trim().ifBlank { seniorName.trim() }
}

private fun collapse(text: String) = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")

fun validateSeniorName(value: String): String? {
    val v = collapse(value)
    return when {
        v.isEmpty() -> "Escribe el nombre completo."
        v.length < 2 -> "El nombre completo debe tener al menos 2 letras."
        v.length > 60 -> "El nombre completo no puede pasar de 60 caracteres."
        else -> null
    }
}

// Es opcional: vacío significa "usar el nombre completo". Solo espacios no vale.
fun validatePreferredName(value: String, forSelf: Boolean = false): String? {
    if (value.isEmpty()) return null
    val v = collapse(value)
    return when {
        v.isEmpty() -> "Escribe cómo quieres que ${if (forSelf) "te" else "lo"} llamen, o deja el campo vacío."
        v.length > 30 -> "El nombre con el que ${if (forSelf) "te" else "lo"} llamarán no puede pasar de 30 caracteres."
        else -> null
    }
}

// Un solo ViewModel para todo el flujo de configuración y para las pantallas de Configuración.
// Toda la red pasa por GuardianRepository.
class ConfigViewModel(
    private val repository: GuardianRepository,
    private val store: ConnectionStore,
) : ViewModel() {

    private val _state = MutableStateFlow(ConfigUiState(forSelf = store.personalMode, paused = store.assistantPaused))
    val state: StateFlow<ConfigUiState> = _state.asStateFlow()

    private var pauseRefresh: Job? = null

    // Al cerrar sesión no puede quedar nada de la cuenta anterior, ni llegar respuestas pendientes
    fun reset() {
        viewModelScope.coroutineContext.cancelChildren()
        _state.value = ConfigUiState()
    }

    // Carga la configuración del servidor y reemplaza el borrador
    fun load() {
        _state.update { it.copy(phase = ConfigPhase.Loading, loadError = null) }
        viewModelScope.launch {
            when (val result = repository.getConfig()) {
                is ConfigResult.Success -> applyServerConfig(result.config)
                is ConfigResult.Invalid -> _state.update { it.copy(phase = ConfigPhase.LoadFailed, loadError = result.message, connectionError = false) }
                is ConfigResult.Failure -> _state.update {
                    it.copy(phase = ConfigPhase.LoadFailed, loadError = result.message, connectionError = result.connection)
                }
            }
        }
    }

    private fun applyServerConfig(config: CaregiverConfig, keepMessages: Boolean = false) {
        store.setupCompleted = config.profile.setupCompleted
        val personal = config.profile.usageMode == USAGE_PERSONAL
        store.personalMode = personal
        store.assistantPaused = config.profile.assistantPaused == true
        _state.update {
            it.copy(
                phase = ConfigPhase.Ready,
                loadError = null,
                connectionError = false,
                forSelf = personal,
                paused = config.profile.assistantPaused == true,
                pauseError = null,
                seniorName = config.profile.seniorName,
                preferredName = config.profile.preferredName,
                setupCompleted = config.profile.setupCompleted,
                services = config.services,
                saving = false,
                saveError = null,
                serverErrors = emptyMap(),
                avisos = if (keepMessages) config.avisos else emptyList(),
            )
        }
    }

    // ---- Pausa del asistente ----

    // Solo actualiza la pausa, sin tocar el borrador; si falla se conserva el último estado
    fun refreshPause() {
        if (pauseRefresh?.isActive == true || _state.value.pauseSaving) return
        pauseRefresh = viewModelScope.launch {
            val result = repository.getConfig()
            if (result is ConfigResult.Success) {
                store.assistantPaused = result.config.profile.assistantPaused == true
                _state.update {
                    it.copy(
                        paused = result.config.profile.assistantPaused == true,
                        // Si se arrancó sin conexión, el panel todavía no tiene los servicios
                        services = it.services.ifEmpty { result.config.services },
                    )
                }
            }
        }
    }

    fun setPaused(paused: Boolean) {
        if (_state.value.pauseSaving) return
        pauseRefresh?.cancel()
        _state.update { it.copy(pauseSaving = true, pauseError = null) }
        viewModelScope.launch {
            when (val result = repository.setPaused(paused)) {
                is ConfigResult.Success -> {
                    val isPaused = result.config.profile.assistantPaused == true
                    store.assistantPaused = isPaused
                    _state.update { it.copy(pauseSaving = false, paused = isPaused) }
                }
                is ConfigResult.Invalid -> _state.update { it.copy(pauseSaving = false, pauseError = result.message) }
                is ConfigResult.Failure -> _state.update {
                    it.copy(pauseSaving = false, pauseError = result.message, connectionError = result.connection)
                }
            }
        }
    }

    // ---- Ediciones del borrador ----

    fun setForSelf(value: Boolean) = _state.update { it.copy(forSelf = value) }

    fun setSeniorName(value: String) =
        _state.update { it.copy(seniorName = value, serverErrors = it.serverErrors - "senior_name") }

    fun setPreferredName(value: String) =
        _state.update { it.copy(preferredName = value, serverErrors = it.serverErrors - "preferred_name") }

    fun setEnabled(id: String, enabled: Boolean) = updateService(id) { it.copy(enabled = enabled) }

    // Un servicio con mode_locked no se puede aflojar: la app ni lo intenta (el servidor igual lo impide)
    fun setMode(id: String, mode: String) = updateService(id) { if (it.modeLocked) it else it.copy(mode = mode) }

    private fun updateService(id: String, change: (ServiceConfig) -> ServiceConfig) =
        _state.update { s ->
            s.copy(
                services = s.services.map { if (it.id == id) change(it) else it },
                serverErrors = s.serverErrors.filterKeys { !it.startsWith("services") },
            )
        }

    fun onContactsImported(count: Int) = _state.update { it.copy(contactsImported = it.contactsImported + count) }

    // ---- Guardar (PUT /app/config) ----

    /**
     * Guarda el borrador. [completeSetup] marca la configuración inicial como terminada.
     * Éxito: [onSaved]. Rechazo del servidor (422): se muestran los errores y se avisa a qué pantalla volver.
     * Sin conexión: queda el mensaje y todo lo escrito sigue ahí.
     */
    fun save(
        completeSetup: Boolean,
        onSaved: () -> Unit,
        onInvalid: (ConfigErrorTarget) -> Unit = {},
        forSelf: Boolean = _state.value.forSelf,
    ) {
        val s = _state.value
        if (s.saving) return
        if (s.dataHasErrors) {
            onInvalid(ConfigErrorTarget.SeniorData)
            return
        }
        _state.update { it.copy(saving = true, saveError = null, avisos = emptyList()) }
        val profile = ProfileConfig(
            seniorName = collapse(s.seniorName),
            preferredName = collapse(s.preferredName),
            setupCompleted = s.setupCompleted || completeSetup,
            usageMode = if (forSelf) USAGE_PERSONAL else USAGE_CAREGIVER,
        )
        val services = s.services.map { ServiceUpdate(it.id, it.enabled, it.mode) }
        viewModelScope.launch {
            when (val result = repository.saveConfig(profile, services)) {
                is ConfigResult.Success -> {
                    applyServerConfig(result.config, keepMessages = true)
                    onSaved()
                }
                is ConfigResult.Invalid -> {
                    _state.update { it.copy(saving = false, serverErrors = result.errors, saveError = result.message) }
                    val toData = result.errors.keys.any { it == "senior_name" || it == "preferred_name" || it == "profile" }
                    onInvalid(if (toData) ConfigErrorTarget.SeniorData else ConfigErrorTarget.Apps)
                }
                is ConfigResult.Failure -> _state.update {
                    it.copy(saving = false, saveError = result.message, connectionError = result.connection)
                }
            }
        }
    }
}

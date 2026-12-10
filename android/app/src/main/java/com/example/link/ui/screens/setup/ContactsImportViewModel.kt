package com.example.link.ui.screens.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.link.data.GuardianRepository
import com.example.link.data.ImportedContact
import com.example.link.data.PhoneContact
import com.example.link.data.PhoneContactsReader
import com.example.link.data.ReplyType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ImportStep { Idle, Reading, Picking, Importing }

data class ContactsImportUiState(
    val step: ImportStep = ImportStep.Idle,
    val showPermissionRationale: Boolean = false, // explicación antes del diálogo del sistema
    val showConsent: Boolean = false,
    val contacts: List<PhoneContact> = emptyList(), // los que se ofrecen en "Elegir cuáles importar"
    val selected: Set<Long> = emptySet(),
    val query: String = "",
    val sent: Int = 0,
    val total: Int = 0,
    val message: String? = null, // resultado final, error o aviso de permiso
)

private enum class ImportMode { ALL, CHOOSE }

// Importa la agenda del teléfono. Nada se envía antes de que la persona acepte el consentimiento.
class ContactsImportViewModel(
    private val reader: PhoneContactsReader,
    private val repository: GuardianRepository,
    // Avisa cuántos contactos se importaron (el resumen final de la configuración los cuenta)
    private val onImported: (Int) -> Unit = {},
) : ViewModel() {

    private val _state = MutableStateFlow(ContactsImportUiState())
    val state: StateFlow<ContactsImportUiState> = _state.asStateFlow()

    private var mode = ImportMode.ALL

    // ---- Botones de la pantalla ----

    fun onImportAllClick(hasPermission: Boolean) {
        mode = ImportMode.ALL
        _state.update { it.copy(message = null) }
        if (hasPermission) askConsent() else askPermission()
    }

    fun onChooseClick(hasPermission: Boolean) {
        mode = ImportMode.CHOOSE
        _state.update { it.copy(message = null) }
        if (hasPermission) loadForPicking() else askPermission()
    }

    // ---- Permiso de contactos ----

    private fun askPermission() = _state.update { it.copy(showPermissionRationale = true) }

    fun onRationaleDismiss() = _state.update {
        it.copy(
            showPermissionRationale = false,
            message = "Sin ese permiso no puedo leer tus contactos. Puedes seguir sin importarlos y hacerlo más adelante."
        )
    }

    // La pantalla ya mostró la explicación y va a abrir el diálogo del sistema
    fun onRationaleContinue() = _state.update { it.copy(showPermissionRationale = false) }

    fun onPermissionResult(granted: Boolean) {
        if (!granted) {
            _state.update {
                it.copy(message = "No diste permiso para leer tus contactos, así que no se importó nada. " +
                    "Puedes seguir sin importarlos o activar el permiso en los ajustes del teléfono.")
            }
            return
        }
        if (mode == ImportMode.ALL) askConsent() else loadForPicking()
    }

    // ---- Selector ----

    private fun loadForPicking() {
        _state.update { it.copy(step = ImportStep.Reading) }
        viewModelScope.launch {
            val contacts = withContext(Dispatchers.IO) { runCatching { reader.readAll() }.getOrDefault(emptyList()) }
            if (contacts.isEmpty()) {
                _state.update { it.copy(step = ImportStep.Idle, message = "No encontré contactos con número en este teléfono.") }
            } else {
                _state.update { it.copy(step = ImportStep.Picking, contacts = contacts, selected = emptySet(), query = "") }
            }
        }
    }

    fun onQueryChange(value: String) = _state.update { it.copy(query = value) }

    fun toggle(id: Long) = _state.update {
        it.copy(selected = if (id in it.selected) it.selected - id else it.selected + id)
    }

    fun selectVisible(ids: List<Long>) = _state.update { it.copy(selected = it.selected + ids) }

    fun clearSelection() = _state.update { it.copy(selected = emptySet()) }

    fun onPickerCancel() = _state.update { it.copy(step = ImportStep.Idle, contacts = emptyList(), selected = emptySet()) }

    fun onPickerConfirm() {
        if (_state.value.selected.isNotEmpty()) askConsent()
    }

    // ---- Consentimiento ----

    private fun askConsent() = _state.update { it.copy(showConsent = true) }

    fun onConsentCancel() = _state.update { it.copy(showConsent = false) }

    fun onConsentAccept() {
        _state.update { it.copy(showConsent = false) }
        viewModelScope.launch {
            val toSend = if (mode == ImportMode.ALL) {
                _state.update { it.copy(step = ImportStep.Reading) }
                withContext(Dispatchers.IO) { runCatching { reader.readAll() }.getOrDefault(emptyList()) }
            } else {
                _state.value.contacts.filter { it.id in _state.value.selected }
            }
            if (toSend.isEmpty()) {
                _state.update { it.copy(step = ImportStep.Idle, message = "No encontré contactos con número en este teléfono.") }
            } else {
                upload(toSend)
            }
        }
    }

    // ---- Envío en lotes ----

    private suspend fun upload(contacts: List<PhoneContact>) {
        _state.update { it.copy(step = ImportStep.Importing, sent = 0, total = contacts.size, message = null) }
        var imported = 0
        var skipped = 0
        for (batch in contacts.chunked(BATCH_SIZE)) {
            val reply = repository.importContacts(batch.map { ImportedContact(it.name, it.phone) })
            if (reply.type != ReplyType.RESULT) {
                // Los lotes anteriores ya quedaron guardados
                onImported(imported)
                _state.update {
                    it.copy(
                        step = ImportStep.Idle,
                        message = "${reply.reply} Alcancé a importar $imported contactos; puedes volver a intentarlo, " +
                            "los que ya están no se duplican."
                    )
                }
                return
            }
            imported += reply.imported
            skipped += reply.skipped
            _state.update { it.copy(sent = it.sent + batch.size) }
        }
        onImported(imported)
        _state.update {
            it.copy(
                step = ImportStep.Idle,
                contacts = emptyList(),
                selected = emptySet(),
                message = "Importé $imported contactos; $skipped no tenían un número válido."
            )
        }
    }

    companion object {
        const val BATCH_SIZE = 200
    }
}

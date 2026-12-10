package com.example.link.ui.screens.contacts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.link.data.ApiResult
import com.example.link.data.Contact
import com.example.link.data.GuardianRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ContactForm(
    val name: String = "",
    val phone: String = "",
    val relation: String = "",
    val saving: Boolean = false,
    val errors: Map<String, String> = emptyMap(),
    val message: String? = null,
)

data class ContactsUiState(
    val loaded: Boolean = false,
    val important: List<Contact> = emptyList(),
    val total: Int = 0, // todos los contactos, no solo los importantes
    val error: String? = null,
    val form: ContactForm? = null, // null = formulario cerrado
)

// Contactos importantes: los comparten la configuración, el panel y la pantalla de uso diario
class ContactsViewModel(private val repository: GuardianRepository) : ViewModel() {

    private val _state = MutableStateFlow(ContactsUiState())
    val state: StateFlow<ContactsUiState> = _state.asStateFlow()

    private var loadJob: Job? = null

    fun load() {
        loadJob?.cancel()
        _state.update { it.copy(error = null) }
        loadJob = viewModelScope.launch {
            when (val result = repository.listContacts(important = true)) {
                is ApiResult.Success -> _state.update {
                    it.copy(loaded = true, important = result.data.contacts, total = result.data.totalAll)
                }
                is ApiResult.Failure -> _state.update { it.copy(error = result.message) }
            }
        }
    }

    // Al cerrar sesión no puede quedar la agenda de la cuenta anterior
    fun reset() {
        viewModelScope.coroutineContext.cancelChildren()
        _state.value = ContactsUiState()
    }

    fun openForm() = _state.update { it.copy(form = ContactForm()) }

    fun closeForm() = _state.update { it.copy(form = null) }

    fun setName(value: String) = updateForm { it.copy(name = value, errors = it.errors - "name", message = null) }

    fun setPhone(value: String) = updateForm { it.copy(phone = value, errors = it.errors - "phone", message = null) }

    fun setRelation(value: String) = updateForm { it.copy(relation = value, errors = it.errors - "relation", message = null) }

    private fun updateForm(change: (ContactForm) -> ContactForm) =
        _state.update { s -> s.copy(form = s.form?.let(change)) }

    fun submit() {
        val form = _state.value.form ?: return
        if (form.saving) return
        updateForm { it.copy(saving = true, message = null) }
        viewModelScope.launch {
            when (val result = repository.addContact(form.name, form.phone, form.relation)) {
                is ApiResult.Success -> {
                    closeForm()
                    load()
                }
                is ApiResult.Failure -> updateForm {
                    it.copy(saving = false, errors = result.errors, message = result.message)
                }
            }
        }
    }
}

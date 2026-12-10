package com.example.link.ui.screens.contacts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.link.data.ApiResult
import com.example.link.data.Contact
import com.example.link.data.GuardianRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AllContactsUiState(
    val query: String = "",
    val contacts: List<Contact> = emptyList(),
    val total: Int = 0, // coincidencias de la búsqueda
    val loading: Boolean = true,
    val busyId: String? = null,
    val toDelete: Contact? = null,
    val error: String? = null,
)

class AllContactsViewModel(private val repository: GuardianRepository) : ViewModel() {

    private val _state = MutableStateFlow(AllContactsUiState())
    val state: StateFlow<AllContactsUiState> = _state.asStateFlow()

    private var loadJob: Job? = null

    init {
        load()
    }

    fun onQueryChange(value: String) {
        _state.update { it.copy(query = value) }
        load(delayMillis = 300)
    }

    fun load(delayMillis: Long = 0) = fetch(offset = 0, delayMillis = delayMillis)

    fun loadMore() {
        if (!_state.value.loading) fetch(offset = _state.value.contacts.size)
    }

    private fun fetch(offset: Int, delayMillis: Long = 0) {
        loadJob?.cancel()
        _state.update { it.copy(loading = true, error = null) }
        loadJob = viewModelScope.launch {
            delay(delayMillis)
            when (val result = repository.listContacts(query = _state.value.query, offset = offset, limit = PAGE)) {
                is ApiResult.Success -> _state.update {
                    val previous = if (offset == 0) emptyList() else it.contacts
                    it.copy(loading = false, contacts = previous + result.data.contacts, total = result.data.total)
                }
                is ApiResult.Failure -> _state.update { it.copy(loading = false, error = result.message) }
            }
        }
    }

    fun toggleImportant(contact: Contact) {
        if (_state.value.busyId != null) return
        _state.update { it.copy(busyId = contact.id, error = null) }
        viewModelScope.launch {
            when (val result = repository.setImportant(contact.id, !contact.important)) {
                is ApiResult.Success -> _state.update { s ->
                    s.copy(busyId = null, contacts = s.contacts.map {
                        if (it.id == contact.id) it.copy(important = !contact.important) else it
                    })
                }
                is ApiResult.Failure -> _state.update { it.copy(busyId = null, error = result.message) }
            }
        }
    }

    fun askDelete(contact: Contact) = _state.update { it.copy(toDelete = contact) }

    fun cancelDelete() = _state.update { it.copy(toDelete = null) }

    fun confirmDelete() {
        val contact = _state.value.toDelete ?: return
        _state.update { it.copy(toDelete = null, busyId = contact.id, error = null) }
        viewModelScope.launch {
            when (val result = repository.deleteContact(contact.id)) {
                is ApiResult.Success -> _state.update { s ->
                    s.copy(busyId = null, contacts = s.contacts.filterNot { it.id == contact.id }, total = s.total - 1)
                }
                is ApiResult.Failure -> _state.update { it.copy(busyId = null, error = result.message) }
            }
        }
    }

    private companion object {
        const val PAGE = 50
    }
}

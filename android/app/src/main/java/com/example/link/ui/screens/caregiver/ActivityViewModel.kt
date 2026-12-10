package com.example.link.ui.screens.caregiver

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.link.data.ActivityEvent
import com.example.link.data.ApiResult
import com.example.link.data.GuardianRepository
import com.example.link.data.TodayCounts
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ActivityUiState(
    val loading: Boolean = true,
    val events: List<ActivityEvent> = emptyList(),
    val today: TodayCounts? = null, // null hasta la primera carga
    val error: String? = null,
)

class ActivityViewModel(private val repository: GuardianRepository) : ViewModel() {

    private val _state = MutableStateFlow(ActivityUiState())
    val state: StateFlow<ActivityUiState> = _state.asStateFlow()

    private var loadJob: Job? = null

    fun load() {
        if (loadJob?.isActive == true) return
        _state.update { it.copy(loading = true, error = null) }
        loadJob = viewModelScope.launch {
            when (val result = repository.getActivity(limit = 5)) {
                is ApiResult.Success -> _state.update {
                    it.copy(loading = false, events = result.data.events, today = result.data.today)
                }
                is ApiResult.Failure -> _state.update { it.copy(loading = false, error = result.message) }
            }
        }
    }
}

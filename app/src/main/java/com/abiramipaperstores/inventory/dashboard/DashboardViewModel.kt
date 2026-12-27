package com.abiramipaperstores.inventory.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.abiramipaperstores.inventory.models.DashboardSummary
import com.abiramipaperstores.inventory.models.User
import com.abiramipaperstores.inventory.repository.ReportRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

sealed interface DashboardUiState {
    data object Loading : DashboardUiState
    data class Success(val summary: DashboardSummary) : DashboardUiState
    data class Error(val message: String) : DashboardUiState
}

class DashboardViewModel(
    reportRepository: ReportRepository,
    val currentUser: User?,
) : ViewModel() {

    private val _isRefreshing = MutableStateFlow(value = false)

    @Suppress("unused")
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _errorTrigger = MutableStateFlow<String?>(null)

    val uiState: StateFlow<DashboardUiState> = combine(
        reportRepository.getDashboardSummaryFlow(),
        _errorTrigger,
    ) { summary, errorMsg ->
        if (errorMsg != null) {
            DashboardUiState.Error(errorMsg)
        } else {
            DashboardUiState.Success(summary)
        }
    }.catch { e ->
        emit(DashboardUiState.Error(e.localizedMessage ?: "Unable to load dashboard data."))
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DashboardUiState.Loading,
    )

    fun refreshDashboard() {
        viewModelScope.launch {
            _isRefreshing.value = true
            _errorTrigger.value = null
            // Trigger flow refresh
            _isRefreshing.value = false
        }
    }

    fun retry() {
        _errorTrigger.value = null
        refreshDashboard()
    }
}

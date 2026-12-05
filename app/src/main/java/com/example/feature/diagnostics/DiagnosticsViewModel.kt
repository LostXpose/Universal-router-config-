package com.example.feature.diagnostics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.domain.model.DiagnosticReport
import com.example.data.repository.DiagnosticsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DiagnosticsUiState(
    val isRunning: Boolean = false,
    val latestReport: DiagnosticReport? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class DiagnosticsViewModel @Inject constructor(
    private val repository: DiagnosticsRepository
) : ViewModel() {

    val history: StateFlow<List<DiagnosticReport>> = repository.historyFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiState = MutableStateFlow(DiagnosticsUiState())
    val uiState: StateFlow<DiagnosticsUiState> = _uiState.asStateFlow()

    fun runDiagnostics() {
        if (_uiState.value.isRunning) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isRunning = true, errorMessage = null)
            runCatching {
                repository.runAndRecord()
            }.onSuccess { report ->
                _uiState.value = DiagnosticsUiState(isRunning = false, latestReport = report)
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isRunning = false,
                    errorMessage = err.message ?: "Diagnostics run failed."
                )
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch { repository.clearHistory() }
    }
}

package com.ecohabit.app.ui.analyze

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ecohabit.app.data.EcoRepository
import com.ecohabit.app.domain.AnalysisOutcome
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Holds the screen state (survives screen rotation) and runs the analysis. */
class AnalyzeViewModel(private val repository: EcoRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(AnalyzeUiState())
    val uiState: StateFlow<AnalyzeUiState> = _uiState.asStateFlow()

    fun onInputChange(text: String) {
        _uiState.update { it.copy(input = text) }
    }

    fun onDistanceChange(value: String) {
        _uiState.update { it.copy(distanceInput = value) }
    }

    /** Sends the current text and distance. Used by both "Analyze" and "Retry", so repeating needs no app restart. */
    fun analyze() {
        if (_uiState.value.status is AnalyzeStatus.Loading) return // ignore double taps

        _uiState.update { it.copy(status = AnalyzeStatus.Loading) }
        val text = _uiState.value.input
        val distance = _uiState.value.distanceInput
        viewModelScope.launch {
            val newStatus = when (val outcome = repository.analyze(text, distance)) {
                is AnalysisOutcome.Success -> AnalyzeStatus.Success(outcome.analysis)
                is AnalysisOutcome.Failure -> AnalyzeStatus.Error(outcome.error)
            }
            _uiState.update { it.copy(status = newStatus) }
        }
    }

    fun retry() = analyze()
}

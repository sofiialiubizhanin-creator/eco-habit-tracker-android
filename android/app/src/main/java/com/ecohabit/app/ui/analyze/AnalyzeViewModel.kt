package com.ecohabit.app.ui.analyze

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.util.Log
import com.ecohabit.app.data.DistanceInput
import com.ecohabit.app.data.EcoRepository
import com.ecohabit.app.data.parseDistanceKm
import com.ecohabit.app.domain.AnalysisOutcome
import com.ecohabit.app.domain.EcoAnalysis
import com.ecohabit.app.domain.HistoryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Holds the screen state (survives screen rotation) and runs the analysis.
 * Every successful result is saved to the local [history]; failures are never saved.
 */
class AnalyzeViewModel(
    private val repository: EcoRepository,
    private val history: HistoryRepository,
    private val clock: () -> Long = System::currentTimeMillis,
    private val logWarning: (String, Throwable) -> Unit = { msg, e -> Log.w("AnalyzeViewModel", msg, e) },
) : ViewModel() {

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
                is AnalysisOutcome.Success -> AnalyzeStatus.Success(
                    analysis = outcome.analysis,
                    savedToHistory = saveToHistory(text, distance, outcome.analysis),
                )
                is AnalysisOutcome.Failure -> AnalyzeStatus.Error(outcome.error)
            }
            _uiState.update { it.copy(status = newStatus) }
        }
    }

    fun retry() = analyze()

    /** Saves a successful result. A storage problem must not hide the result, so it is only logged. */
    private suspend fun saveToHistory(text: String, distance: String, analysis: EcoAnalysis): Boolean = try {
        val distanceKm = (parseDistanceKm(distance) as? DistanceInput.Km)?.value // valid: the request succeeded
        history.add(text.trim(), distanceKm, analysis, receivedAt = clock())
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logWarning("Could not save the result to history", e)
        false
    }
}

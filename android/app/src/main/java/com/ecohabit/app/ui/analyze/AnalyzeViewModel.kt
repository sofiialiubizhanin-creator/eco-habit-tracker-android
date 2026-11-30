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
import com.ecohabit.app.domain.WaitingSave
import com.ecohabit.app.domain.progress.Badge
import com.ecohabit.app.domain.progress.badges
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.TimeZone

/**
 * Holds the screen state (survives screen rotation) and runs the analysis.
 * Every successful result is saved to the local [history]; failures are never saved.
 */
class AnalyzeViewModel(
    private val repository: EcoRepository,
    private val history: HistoryRepository,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> TimeZone = TimeZone::getDefault,
    private val logWarning: (String, Throwable) -> Unit = { msg, e -> Log.w("AnalyzeViewModel", msg, e) },
) : ViewModel() {

    /** Text and distance of the last request sent, used by "Save for later" (the fields may be edited meanwhile). */
    private var lastRequest: Pair<String, String>? = null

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
        lastRequest = text to distance
        viewModelScope.launch {
            val newStatus = when (val outcome = repository.analyze(text, distance)) {
                is AnalysisOutcome.Success -> {
                    val before = earnedBadges()
                    val saved = saveToHistory(text, distance, outcome.analysis)
                    // Only claim "new" if both reads worked; otherwise show nothing rather than wrong badges.
                    val after = if (saved && before != null) earnedBadges() else null
                    AnalyzeStatus.Success(
                        analysis = outcome.analysis,
                        savedToHistory = saved,
                        newBadges = if (after != null && before != null) (after - before).toList() else emptyList(),
                    )
                }
                is AnalysisOutcome.Failure -> AnalyzeStatus.Error(outcome.error)
            }
            _uiState.update { it.copy(status = newStatus) }
        }
    }

    fun retry() = analyze()

    /**
     * Keeps the failed request as a WAITING record in the history (only after "can't reach the server").
     * Never saved as COMPLETE; an identical waiting request isn't saved twice; repeated taps are ignored.
     */
    fun saveForLater() {
        val status = _uiState.value.status as? AnalyzeStatus.Error ?: return
        if (!status.canSaveForLater || status.saveForLater != SaveForLater.NotSaved) return
        val (text, distance) = lastRequest ?: return
        setSaveForLater(SaveForLater.Saving)
        viewModelScope.launch {
            val result = try {
                val distanceKm = (parseDistanceKm(distance) as? DistanceInput.Km)?.value // validated before sending
                when (history.addWaiting(text.trim(), distanceKm, savedAt = clock())) {
                    is WaitingSave.Saved -> SaveForLater.Saved
                    is WaitingSave.AlreadyWaiting -> SaveForLater.AlreadyWaiting
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logWarning("Could not save the request for later", e)
                SaveForLater.Failed
            }
            setSaveForLater(result)
        }
    }

    private fun setSaveForLater(value: SaveForLater) {
        _uiState.update { state ->
            val error = state.status as? AnalyzeStatus.Error ?: return@update state
            state.copy(status = error.copy(saveForLater = value))
        }
    }

    /** Saves a successful result. A storage problem must not hide the result, so it is only logged. */
    /** Badges earned by the current history, or null if the history can't be read (then no "new badge" is shown). */
    private suspend fun earnedBadges(): Set<Badge>? = try {
        badges(history.observeAll().first(), zone()).filter { it.earned }.map { it.badge }.toSet()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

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

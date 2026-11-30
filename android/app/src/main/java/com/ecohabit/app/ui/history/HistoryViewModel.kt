package com.ecohabit.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ecohabit.app.data.EcoRepository
import com.ecohabit.app.domain.AnalysisError
import com.ecohabit.app.domain.AnalysisOutcome
import com.ecohabit.app.domain.HistoryRecord
import com.ecohabit.app.domain.HistoryRepository
import com.ecohabit.app.domain.RecordStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** An action that waits for the user's confirmation in a dialog. */
sealed interface PendingConfirmation {
    data class DeleteOne(val id: Long) : PendingConfirmation
    data object ClearAll : PendingConfirmation
}

/** Outcome of the last manual send, shown once to the user. [error] is null on success. */
data class SendFeedback(val recordId: Long, val error: AnalysisError?)

/**
 * History list, details of one record, deleting with confirmation, and manual sending of WAITING requests.
 * Deleting never happens directly: request → dialog → confirm.
 */
class HistoryViewModel(
    private val history: HistoryRepository,
    private val network: EcoRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    val uiState: StateFlow<HistoryUiState> = history.observeAll()
        .map { records -> if (records.isEmpty()) HistoryUiState.Empty else HistoryUiState.Content(records) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState.Loading)

    private val _openRecord = MutableStateFlow<HistoryRecord?>(null)

    /** The record whose details are shown, or null when the list is shown. Read once, never re-analyzed. */
    val openRecord: StateFlow<HistoryRecord?> = _openRecord.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _pendingConfirmation.asStateFlow()

    private val _sending = MutableStateFlow<Set<Long>>(emptySet())

    /** IDs of waiting requests being sent right now; their Send button is disabled. */
    val sending: StateFlow<Set<Long>> = _sending.asStateFlow()

    private val _sendFeedback = MutableStateFlow<SendFeedback?>(null)
    val sendFeedback: StateFlow<SendFeedback?> = _sendFeedback.asStateFlow()

    /**
     * Sends a WAITING request to the backend. Protection against double sending: an ID that is already being
     * sent is ignored, and the database only completes a record that is still WAITING.
     * On failure the record stays WAITING and can be sent again; no error text is stored.
     */
    fun send(id: Long) {
        if (!markSending(id)) return // already being sent: ignore the second tap
        _sendFeedback.value = null
        viewModelScope.launch {
            try {
                val record = history.get(id)
                if (record == null || record.status != RecordStatus.WAITING) return@launch
                val distance = record.distanceKm?.let(::formatKm).orEmpty()
                when (val outcome = network.analyze(record.inputText, distance)) {
                    is AnalysisOutcome.Success -> {
                        history.completeWaiting(id, outcome.analysis, receivedAt = clock())
                        _sendFeedback.value = SendFeedback(id, error = null)
                    }
                    is AnalysisOutcome.Failure -> _sendFeedback.value = SendFeedback(id, outcome.error)
                }
                if (_openRecord.value?.id == id) _openRecord.value = history.get(id) // show the new state
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _sendFeedback.value = SendFeedback(id, AnalysisError.Unknown) // e.g. storage error; still WAITING
            } finally {
                _sending.update { it - id }
            }
        }
    }

    fun dismissSendFeedback() {
        _sendFeedback.value = null
    }

    /** Returns false if [id] is already being sent. Called on the main thread (UI events), so check-and-add can't interleave. */
    private fun markSending(id: Long): Boolean {
        val current = _sending.value
        if (id in current) return false
        _sending.value = current + id
        return true
    }

    fun open(id: Long) {
        viewModelScope.launch { _openRecord.value = history.get(id) } // null if it was deleted meanwhile
    }

    fun closeDetails() {
        _openRecord.value = null
    }

    fun requestDelete(id: Long) {
        _pendingConfirmation.value = PendingConfirmation.DeleteOne(id)
    }

    fun requestClearAll() {
        _pendingConfirmation.value = PendingConfirmation.ClearAll
    }

    fun cancelConfirmation() {
        _pendingConfirmation.value = null
    }

    /** Performs the action the user just confirmed in the dialog. */
    fun confirm() {
        val action = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null
        viewModelScope.launch {
            when (action) {
                is PendingConfirmation.DeleteOne -> {
                    history.delete(action.id)
                    if (_openRecord.value?.id == action.id) _openRecord.value = null
                }
                PendingConfirmation.ClearAll -> {
                    history.clear()
                    _openRecord.value = null
                }
            }
        }
    }
}

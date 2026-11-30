package com.ecohabit.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ecohabit.app.domain.HistoryRecord
import com.ecohabit.app.domain.HistoryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** An action that waits for the user's confirmation in a dialog. */
sealed interface PendingConfirmation {
    data class DeleteOne(val id: Long) : PendingConfirmation
    data object ClearAll : PendingConfirmation
}

/**
 * History list, details of one record, and deleting with confirmation.
 * Deleting never happens directly: request → dialog → confirm.
 */
class HistoryViewModel(private val history: HistoryRepository) : ViewModel() {

    val uiState: StateFlow<HistoryUiState> = history.observeAll()
        .map { records -> if (records.isEmpty()) HistoryUiState.Empty else HistoryUiState.Content(records) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState.Loading)

    private val _openRecord = MutableStateFlow<HistoryRecord?>(null)

    /** The record whose details are shown, or null when the list is shown. Read once, never re-analyzed. */
    val openRecord: StateFlow<HistoryRecord?> = _openRecord.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _pendingConfirmation.asStateFlow()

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

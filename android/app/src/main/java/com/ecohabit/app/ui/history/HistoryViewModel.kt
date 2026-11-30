package com.ecohabit.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ecohabit.app.domain.HistoryRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Provides the history list. Updates automatically when a record is added or deleted. */
class HistoryViewModel(private val history: HistoryRepository) : ViewModel() {

    val uiState: StateFlow<HistoryUiState> = history.observeAll()
        .map { records -> if (records.isEmpty()) HistoryUiState.Empty else HistoryUiState.Content(records) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState.Loading)
}

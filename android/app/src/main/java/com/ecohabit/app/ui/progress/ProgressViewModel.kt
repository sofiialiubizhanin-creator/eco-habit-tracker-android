package com.ecohabit.app.ui.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ecohabit.app.domain.HistoryRepository
import com.ecohabit.app.domain.progress.BadgeState
import com.ecohabit.app.domain.progress.WeeklyChecklist
import com.ecohabit.app.domain.progress.badges
import com.ecohabit.app.domain.progress.weeklyChecklist
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.util.TimeZone

sealed interface ProgressUiState {
    data object Loading : ProgressUiState
    data class Content(val checklist: WeeklyChecklist, val badges: List<BadgeState>) : ProgressUiState {
        val earnedCount: Int get() = badges.count { it.earned }
    }
}

/** Weekly checklist and badges, recalculated whenever the history changes. */
class ProgressViewModel(
    history: HistoryRepository,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> TimeZone = TimeZone::getDefault,
) : ViewModel() {

    val uiState: StateFlow<ProgressUiState> = history.observeAll()
        .map { records ->
            ProgressUiState.Content(
                checklist = weeklyChecklist(records, clock(), zone()),
                badges = badges(records, zone()),
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProgressUiState.Loading)
}

package com.ecohabit.app.ui.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ecohabit.app.domain.AnalysisError
import com.ecohabit.app.domain.CoachOutcome
import com.ecohabit.app.domain.CoachPlan
import com.ecohabit.app.domain.CoachRepository
import com.ecohabit.app.domain.HistoryRepository
import com.ecohabit.app.domain.progress.BadgeState
import com.ecohabit.app.domain.progress.WeeklyChecklist
import com.ecohabit.app.domain.progress.badges
import com.ecohabit.app.domain.progress.weeklyChecklist
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.TimeZone

sealed interface ProgressUiState {
    data object Loading : ProgressUiState
    data class Content(val checklist: WeeklyChecklist, val badges: List<BadgeState>) : ProgressUiState {
        val earnedCount: Int get() = badges.count { it.earned }
    }
}

/** States of the Weekly Eco Coach card (Phase 6). */
sealed interface CoachUiState {
    data object Idle : CoachUiState
    data object Loading : CoachUiState
    data class Success(val plan: CoachPlan) : CoachUiState
    /** No result needed: all goals are done. */
    data class AllDone(val summary: String) : CoachUiState
    data class Error(val error: AnalysisError) : CoachUiState
}

/** Weekly checklist and badges (recalculated whenever the history changes) and the Weekly Eco Coach. */
class ProgressViewModel(
    history: HistoryRepository,
    private val coach: CoachRepository,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> TimeZone = TimeZone::getDefault,
    private val language: () -> String = { if (Locale.getDefault().language == "uk") "uk" else "en" },
) : ViewModel() {

    val uiState: StateFlow<ProgressUiState> = history.observeAll()
        .map { records ->
            ProgressUiState.Content(
                checklist = weeklyChecklist(records, clock(), zone()),
                badges = badges(records, zone()),
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProgressUiState.Loading)

    private val _coach = MutableStateFlow<CoachUiState>(CoachUiState.Idle)
    val coachState: StateFlow<CoachUiState> = _coach.asStateFlow()

    /** "Get my eco plan" and "Retry": asks the coach for the current week's checklist. Double taps are ignored. */
    fun requestPlan() {
        if (_coach.value is CoachUiState.Loading) return
        val checklist = (uiState.value as? ProgressUiState.Content)?.checklist ?: return
        _coach.value = CoachUiState.Loading
        viewModelScope.launch {
            _coach.value = when (val outcome = coach.plan(checklist, language())) {
                is CoachOutcome.Success ->
                    if (outcome.plan.allGoalsDone) CoachUiState.AllDone(outcome.plan.summary)
                    else CoachUiState.Success(outcome.plan)
                is CoachOutcome.Failure -> CoachUiState.Error(outcome.error)
            }
        }
    }
}

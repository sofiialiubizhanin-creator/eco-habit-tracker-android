package com.ecohabit.app.domain

import com.ecohabit.app.domain.progress.ChecklistGoal
import com.ecohabit.app.domain.progress.WeeklyChecklist

/** Weekly Eco Coach (Phase 6): a plan for this week's unmet goals, in the app's own model. */
data class CoachPlan(
    val suggestions: List<CoachSuggestion>,
    val summary: String,
    val allGoalsDone: Boolean,
    /** True if the backend's rule-based fallback answered because the AI failed. */
    val isFallback: Boolean,
)

data class CoachSuggestion(
    val goal: ChecklistGoal,
    val title: String,
    val action: String,
    val estimatedCo2Kg: Double,
)

sealed interface CoachOutcome {
    data class Success(val plan: CoachPlan) : CoachOutcome
    data class Failure(val error: AnalysisError) : CoachOutcome
}

/** Asks the backend for a plan. The UI uses only this interface. Never throws. */
interface CoachRepository {
    /** [language]: "en" or "uk". */
    suspend fun plan(checklist: WeeklyChecklist, language: String): CoachOutcome
}

/** The API id of each checklist goal (same order and meaning as the backend's WeeklyGoal). */
val ChecklistGoal.apiId: String
    get() = when (this) {
        ChecklistGoal.CYCLE_OR_WALK -> "cycle_or_walk_km"
        ChecklistGoal.PLANT_MEALS -> "plant_meals"
        ChecklistGoal.RECYCLE -> "recycle"
        ChecklistGoal.SAVE_WATER -> "save_water"
        ChecklistGoal.SAVE_CO2 -> "save_co2_kg"
    }

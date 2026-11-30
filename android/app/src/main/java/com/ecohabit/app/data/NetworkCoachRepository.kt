package com.ecohabit.app.data

import com.ecohabit.app.data.remote.CoachGoalDto
import com.ecohabit.app.data.remote.CoachRequestDto
import com.ecohabit.app.data.remote.CoachResponseDto
import com.ecohabit.app.data.remote.EcoApi
import com.ecohabit.app.domain.AnalysisError
import com.ecohabit.app.domain.CoachOutcome
import com.ecohabit.app.domain.CoachPlan
import com.ecohabit.app.domain.CoachRepository
import com.ecohabit.app.domain.CoachSuggestion
import com.ecohabit.app.domain.apiId
import com.ecohabit.app.domain.progress.ChecklistGoal
import com.ecohabit.app.domain.progress.WeeklyChecklist
import kotlin.coroutines.cancellation.CancellationException

/** [CoachRepository] over HTTP. Same error categories as the analysis (toAnalysisError). */
class NetworkCoachRepository(private val api: EcoApi) : CoachRepository {

    override suspend fun plan(checklist: WeeklyChecklist, language: String): CoachOutcome = try {
        val dto = api.coach(checklist.toCoachRequest(language))
        dto.toDomain()?.let { CoachOutcome.Success(it) } ?: CoachOutcome.Failure(AnalysisError.InvalidResponse)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        CoachOutcome.Failure(e.toAnalysisError())
    }
}

/** Data preparation: only the 5 goal numbers and the language. No texts, no history. */
internal fun WeeklyChecklist.toCoachRequest(language: String) = CoachRequestDto(
    goals = items.map { CoachGoalDto(it.goal.apiId, it.progress.current, it.progress.target) },
    language = if (language == "uk") "uk" else "en",
)

/** DTO -> domain. Unknown goals are skipped; a plan with unmet goals but no usable suggestion is invalid. */
internal fun CoachResponseDto.toDomain(): CoachPlan? {
    val byId = ChecklistGoal.entries.associateBy { it.apiId }
    val suggestions = suggestions.mapNotNull { s ->
        val goal = byId[s.goal] ?: return@mapNotNull null
        if (s.estimatedCo2Kg.isNaN() || s.estimatedCo2Kg < 0) return@mapNotNull null
        CoachSuggestion(goal, s.title, s.action, s.estimatedCo2Kg)
    }
    if (!allGoalsDone && suggestions.isEmpty()) return null
    return CoachPlan(suggestions, summary, allGoalsDone, isFallback = source == "fallback")
}

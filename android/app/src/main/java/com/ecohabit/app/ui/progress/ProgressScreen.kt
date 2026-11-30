package com.ecohabit.app.ui.progress

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ecohabit.app.R
import com.ecohabit.app.domain.AnalysisError
import com.ecohabit.app.domain.CoachPlan
import com.ecohabit.app.domain.CoachSuggestion
import com.ecohabit.app.domain.progress.Badge
import com.ecohabit.app.domain.progress.BadgeState
import com.ecohabit.app.domain.progress.ChecklistGoal
import com.ecohabit.app.domain.progress.ChecklistItem
import com.ecohabit.app.domain.progress.GoalProgress
import com.ecohabit.app.domain.progress.Measure
import com.ecohabit.app.domain.progress.WeeklyChecklist
import com.ecohabit.app.ui.common.errorMessage
import com.ecohabit.app.ui.history.formatKm
import com.ecohabit.app.ui.theme.EcoHabitTheme
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProgressScreen(viewModel: ProgressViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val coach by viewModel.coachState.collectAsStateWithLifecycle()
    ProgressContent(state, coach, onRequestPlan = viewModel::requestPlan, modifier = modifier)
}

@Composable
fun ProgressContent(
    state: ProgressUiState,
    coach: CoachUiState = CoachUiState.Idle,
    onRequestPlan: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    when (state) {
        ProgressUiState.Loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        is ProgressUiState.Content -> Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            WeeklySection(state.checklist)
            CoachSection(coach, onRequestPlan)
            Spacer(Modifier.padding(4.dp))
            Text(
                stringResource(R.string.progress_badges_title, state.earnedCount, state.badges.size),
                style = MaterialTheme.typography.headlineSmall,
            )
            state.badges.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { BadgeCard(it, Modifier.weight(1f)) }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            Text(
                stringResource(R.string.progress_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WeeklySection(checklist: WeeklyChecklist) {
    val dates = DateFormat.getDateInstance(DateFormat.SHORT)
    Text(stringResource(R.string.progress_week_title), style = MaterialTheme.typography.headlineSmall)
    Text(
        stringResource(
            R.string.progress_week_range,
            dates.format(Date(checklist.weekStart)),
            dates.format(Date(checklist.weekEnd - 1)),
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (checklist.allDone) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
            Text(stringResource(R.string.progress_week_complete), Modifier.padding(12.dp), fontWeight = FontWeight.Bold)
        }
    }
    checklist.items.forEach { ChecklistRow(it) }
}

/** Weekly Eco Coach (Phase 6): button, loading, plan, "all done" and error with Retry. */
@Composable
private fun CoachSection(coach: CoachUiState, onRequestPlan: () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.coach_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            when (coach) {
                CoachUiState.Idle -> {
                    Text(stringResource(R.string.coach_intro), style = MaterialTheme.typography.bodyMedium)
                    FilledTonalButton(onClick = onRequestPlan) { Text(stringResource(R.string.coach_button)) }
                }
                CoachUiState.Loading -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(Modifier.padding(2.dp), strokeWidth = 2.dp)
                    Text(stringResource(R.string.coach_loading))
                }
                is CoachUiState.Success -> {
                    PlanContent(coach.plan)
                    OutlinedButton(onClick = onRequestPlan) { Text(stringResource(R.string.coach_again)) }
                }
                is CoachUiState.AllDone -> Text(coach.summary, style = MaterialTheme.typography.bodyLarge)
                is CoachUiState.Error -> {
                    Text(
                        errorMessage(coach.error),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedButton(onClick = onRequestPlan) { Text(stringResource(R.string.retry_button)) }
                }
            }
        }
    }
}

@Composable
private fun PlanContent(plan: CoachPlan) {
    if (plan.isFallback) {
        Text(stringResource(R.string.coach_fallback_note), style = MaterialTheme.typography.labelMedium)
    }
    Text(plan.summary, style = MaterialTheme.typography.bodyMedium)
    plan.suggestions.forEach { SuggestionCard(it) }
}

@Composable
private fun SuggestionCard(suggestion: CoachSuggestion) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "${suggestion.goal.emoji} ${suggestion.title}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(suggestion.action, style = MaterialTheme.typography.bodyMedium)
            Text(
                stringResource(R.string.coach_co2, String.format(Locale.US, "%.1f", suggestion.estimatedCo2Kg)),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@Composable
private fun ChecklistRow(item: ChecklistItem) {
    val done = item.progress.done
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "${if (done) "✅" else item.goal.emoji} ${stringResource(goalName(item.goal))}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (done) FontWeight.Bold else FontWeight.Normal,
                )
                Text(progressText(item.progress, item.goal.measure), style = MaterialTheme.typography.bodySmall)
            }
            LinearProgressIndicator(progress = { item.progress.fraction }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun BadgeCard(state: BadgeState, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = if (state.earned) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // The sticker: in colour when earned, faded while locked.
            Text(state.badge.emoji, fontSize = 40.sp, modifier = Modifier.alpha(if (state.earned) 1f else 0.3f))
            Text(stringResource(badgeName(state.badge)), fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(
                stringResource(badgeGoal(state.badge)),
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )
            if (state.earned) {
                Text(stringResource(R.string.progress_badge_earned), style = MaterialTheme.typography.labelMedium)
            } else {
                LinearProgressIndicator(progress = { state.progress.fraction }, modifier = Modifier.fillMaxWidth())
                Text(progressText(state.progress, state.badge.measure), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/** "12.5 / 20 km", "2 / 3", "3.2 / 5 kg". */
@Composable
private fun progressText(progress: GoalProgress, measure: Measure?): String {
    val current = formatKm(progress.current.coerceAtMost(progress.target).let { Math.round(it * 10) / 10.0 })
    val target = formatKm(progress.target)
    return when (measure) {
        Measure.KM_BICYCLE_OR_WALKING, Measure.KM_BICYCLE, Measure.KM_WALKING ->
            stringResource(R.string.progress_value_km, current, target)
        Measure.CO2_KG -> stringResource(R.string.progress_value_kg, current, target)
        else -> stringResource(R.string.progress_value_count, current, target)
    }
}

@StringRes
private fun goalName(goal: ChecklistGoal): Int = when (goal) {
    ChecklistGoal.CYCLE_OR_WALK -> R.string.goal_cycle_or_walk
    ChecklistGoal.PLANT_MEALS -> R.string.goal_plant_meals
    ChecklistGoal.RECYCLE -> R.string.goal_recycle
    ChecklistGoal.SAVE_WATER -> R.string.goal_save_water
    ChecklistGoal.SAVE_CO2 -> R.string.goal_save_co2
}

@StringRes
internal fun badgeName(badge: Badge): Int = when (badge) {
    Badge.CYCLIST -> R.string.badge_cyclist
    Badge.WALKER -> R.string.badge_walker
    Badge.COMMUTER -> R.string.badge_commuter
    Badge.RECYCLER -> R.string.badge_recycler
    Badge.GREEN_EATER -> R.string.badge_green_eater
    Badge.WATER_SAVER -> R.string.badge_water_saver
    Badge.CO2_HERO -> R.string.badge_co2_hero
    Badge.PERFECT_WEEK -> R.string.badge_perfect_week
}

@StringRes
private fun badgeGoal(badge: Badge): Int = when (badge) {
    Badge.CYCLIST -> R.string.badge_cyclist_goal
    Badge.WALKER -> R.string.badge_walker_goal
    Badge.COMMUTER -> R.string.badge_commuter_goal
    Badge.RECYCLER -> R.string.badge_recycler_goal
    Badge.GREEN_EATER -> R.string.badge_green_eater_goal
    Badge.WATER_SAVER -> R.string.badge_water_saver_goal
    Badge.CO2_HERO -> R.string.badge_co2_hero_goal
    Badge.PERFECT_WEEK -> R.string.badge_perfect_week_goal
}

@Preview(showBackground = true, name = "Progress")
@Composable
private fun PreviewProgress() = EcoHabitTheme {
    val checklist = WeeklyChecklist(
        weekStart = 1_764_453_600_000,
        weekEnd = 1_765_058_400_000,
        items = ChecklistGoal.entries.mapIndexed { i, goal -> ChecklistItem(goal, GoalProgress(goal.target * i / 4, goal.target)) },
    )
    val badges = Badge.entries.mapIndexed { i, badge -> BadgeState(badge, GoalProgress(if (i < 2) badge.target else badge.target / 3, badge.target)) }
    ProgressContent(ProgressUiState.Content(checklist, badges), coach = previewCoach)
}

private val previewCoach = CoachUiState.Success(
    CoachPlan(
        suggestions = listOf(
            CoachSuggestion(ChecklistGoal.SAVE_WATER, "Shorter showers", "Keep your next three showers under 5 minutes.", 0.9),
            CoachSuggestion(ChecklistGoal.PLANT_MEALS, "Two plant-based lunches", "Swap meat for lentils in two lunches.", 2.0),
        ),
        summary = "Water and two lunches will close most of your gaps.",
        allGoalsDone = false,
        isFallback = false,
    ),
)

@Preview(showBackground = true, name = "Coach: error")
@Composable
private fun PreviewCoachError() = EcoHabitTheme {
    Column(Modifier.padding(16.dp)) { CoachSection(CoachUiState.Error(AnalysisError.NoConnection)) {} }
}

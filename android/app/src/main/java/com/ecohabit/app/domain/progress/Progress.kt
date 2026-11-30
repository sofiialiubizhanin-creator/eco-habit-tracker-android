package com.ecohabit.app.domain.progress

import com.ecohabit.app.domain.EcoCategory
import com.ecohabit.app.domain.HistoryRecord
import com.ecohabit.app.domain.RecordStatus
import com.ecohabit.app.domain.TransportMode
import java.util.Calendar
import java.util.TimeZone

/**
 * Weekly checklist and badges, calculated from the history (docs/plans/progress-badges-plan.md).
 * Pure Kotlin: no Android, no storage. Only COMPLETE records count; kilometres come from the distance field.
 */

/** What is measured, and in which unit. */
enum class Measure { KM_BICYCLE_OR_WALKING, KM_BICYCLE, KM_WALKING, PUBLIC_TRANSPORT_TRIPS, FOOD_ACTIONS, WASTE_ACTIONS, WATER_ACTIONS, CO2_KG }

/** The fixed weekly checklist (resets every Monday). */
enum class ChecklistGoal(val emoji: String, val measure: Measure, val target: Double) {
    CYCLE_OR_WALK("🚲", Measure.KM_BICYCLE_OR_WALKING, 20.0),
    PLANT_MEALS("🥗", Measure.FOOD_ACTIONS, 3.0),
    RECYCLE("♻️", Measure.WASTE_ACTIONS, 2.0),
    SAVE_WATER("💧", Measure.WATER_ACTIONS, 3.0),
    SAVE_CO2("🌍", Measure.CO2_KG, 5.0),
}

/** Long-term badges over the whole history. PERFECT_WEEK counts weeks with the whole checklist done. */
enum class Badge(val emoji: String, val measure: Measure?, val target: Double) {
    CYCLIST("🚲", Measure.KM_BICYCLE, 100.0),
    WALKER("🚶", Measure.KM_WALKING, 50.0),
    COMMUTER("🚌", Measure.PUBLIC_TRANSPORT_TRIPS, 20.0),
    RECYCLER("♻️", Measure.WASTE_ACTIONS, 10.0),
    GREEN_EATER("🥗", Measure.FOOD_ACTIONS, 10.0),
    WATER_SAVER("💧", Measure.WATER_ACTIONS, 10.0),
    CO2_HERO("🌍", Measure.CO2_KG, 50.0),
    PERFECT_WEEK("⭐", null, 1.0),
}

data class GoalProgress(val current: Double, val target: Double) {
    val done: Boolean get() = current >= target
    /** 0.0–1.0 for a progress bar. */
    val fraction: Float get() = (current / target).coerceIn(0.0, 1.0).toFloat()
}

data class ChecklistItem(val goal: ChecklistGoal, val progress: GoalProgress)

data class WeeklyChecklist(val weekStart: Long, val weekEnd: Long, val items: List<ChecklistItem>) {
    val allDone: Boolean get() = items.all { it.progress.done }
}

data class BadgeState(val badge: Badge, val progress: GoalProgress) {
    val earned: Boolean get() = progress.done
}

/** Start of the week (Monday 00:00) containing [time], in [zone]. */
fun weekStart(time: Long, zone: TimeZone): Long = Calendar.getInstance(zone).run {
    firstDayOfWeek = Calendar.MONDAY
    timeInMillis = time
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
    val daysSinceMonday = (get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY + 7) % 7
    add(Calendar.DAY_OF_MONTH, -daysSinceMonday)
    timeInMillis
}

/** Start of the next week (handles 23/25-hour days around daylight-saving changes). */
fun nextWeekStart(weekStart: Long, zone: TimeZone): Long = Calendar.getInstance(zone).run {
    timeInMillis = weekStart
    add(Calendar.DAY_OF_MONTH, 7)
    timeInMillis
}

fun weeklyChecklist(records: List<HistoryRecord>, now: Long, zone: TimeZone): WeeklyChecklist {
    val start = weekStart(now, zone)
    val end = nextWeekStart(start, zone)
    val thisWeek = completed(records).filter { it.time in start until end }
    return WeeklyChecklist(start, end, checklistItems(thisWeek))
}

fun badges(records: List<HistoryRecord>, zone: TimeZone): List<BadgeState> {
    val done = completed(records)
    return Badge.entries.map { badge ->
        val current = badge.measure?.let { measure(done, it) } ?: perfectWeeks(done, zone).toDouble()
        BadgeState(badge, GoalProgress(current, badge.target))
    }
}

/** Number of weeks in which the whole checklist was done. */
fun perfectWeeks(records: List<HistoryRecord>, zone: TimeZone): Int =
    completed(records)
        .groupBy { weekStart(it.time, zone) }
        .values
        .count { week -> checklistItems(week).all { it.progress.done } }

private fun checklistItems(records: List<HistoryRecord>) =
    ChecklistGoal.entries.map { ChecklistItem(it, GoalProgress(measure(records, it.measure), it.target)) }

private fun completed(records: List<HistoryRecord>) =
    records.filter { it.status == RecordStatus.COMPLETE && it.analysis != null }

private fun measure(records: List<HistoryRecord>, measure: Measure): Double = when (measure) {
    Measure.KM_BICYCLE_OR_WALKING -> km(records, TransportMode.BICYCLE, TransportMode.WALKING)
    Measure.KM_BICYCLE -> km(records, TransportMode.BICYCLE)
    Measure.KM_WALKING -> km(records, TransportMode.WALKING)
    Measure.PUBLIC_TRANSPORT_TRIPS -> records.count { it.analysis?.transportMode == TransportMode.PUBLIC_TRANSPORT }.toDouble()
    Measure.FOOD_ACTIONS -> ecoActions(records, EcoCategory.FOOD)
    Measure.WASTE_ACTIONS -> ecoActions(records, EcoCategory.WASTE)
    Measure.WATER_ACTIONS -> ecoActions(records, EcoCategory.WATER)
    Measure.CO2_KG -> records.sumOf { it.analysis?.co2SavedKg ?: 0.0 }
}

/** Kilometres from the distance field of transport records with one of [modes]; no distance -> 0 km. */
private fun km(records: List<HistoryRecord>, vararg modes: TransportMode) =
    records.filter { it.analysis?.transportMode in modes }.sumOf { it.distanceKm ?: 0.0 }

private fun ecoActions(records: List<HistoryRecord>, category: EcoCategory) =
    records.count { it.analysis?.category == category && it.analysis?.isEcoAction == true }.toDouble()

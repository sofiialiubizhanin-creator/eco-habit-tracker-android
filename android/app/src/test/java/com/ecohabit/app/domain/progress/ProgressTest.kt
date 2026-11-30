package com.ecohabit.app.domain.progress

import com.ecohabit.app.domain.EcoAnalysis
import com.ecohabit.app.domain.EcoCategory
import com.ecohabit.app.domain.HistoryRecord
import com.ecohabit.app.domain.RecordStatus
import com.ecohabit.app.domain.TransportMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ProgressTest {

    private val zone = TimeZone.getTimeZone("Europe/Kyiv")

    /** Epoch ms for a local date/time in [zone]. 2026-11-30 is a Monday. */
    private fun at(year: Int, month: Int, day: Int, hour: Int = 12, minute: Int = 0): Long =
        Calendar.getInstance(zone).apply {
            clear()
            set(year, month - 1, day, hour, minute)
        }.timeInMillis

    private var nextId = 1L

    private fun record(
        time: Long,
        category: EcoCategory = EcoCategory.TRANSPORT,
        mode: TransportMode? = null,
        km: Double? = null,
        co2: Double = 0.5,
        eco: Boolean = true,
        status: RecordStatus = RecordStatus.COMPLETE,
    ) = HistoryRecord(
        id = nextId++, time = time, inputText = "x", distanceKm = km,
        analysis = if (status == RecordStatus.WAITING) null else EcoAnalysis(category, eco, co2, "tip", 1, mode),
        status = status,
    )

    private fun WeeklyChecklist.item(goal: ChecklistGoal) = items.single { it.goal == goal }.progress
    private fun List<BadgeState>.of(badge: Badge) = single { it.badge == badge }

    // --- week boundaries -------------------------------------------------------------------

    @Test
    fun weekStartsOnMonday_inTheLocalZone() {
        assertEquals(at(2026, 11, 30, 0, 0), weekStart(at(2026, 12, 3, 18), zone)) // Thursday -> Monday
        assertEquals(at(2026, 11, 30, 0, 0), weekStart(at(2026, 11, 30, 0, 0), zone)) // Monday 00:00 itself
        assertEquals(at(2026, 11, 23, 0, 0), weekStart(at(2026, 11, 29, 23, 59), zone)) // Sunday 23:59 -> previous week
        assertEquals(at(2026, 12, 7, 0, 0), nextWeekStart(at(2026, 11, 30, 0, 0), zone))
    }

    @Test
    fun checklist_countsOnlyThisWeek() {
        val now = at(2026, 12, 2)
        val records = listOf(
            record(at(2026, 11, 29, 23, 59), mode = TransportMode.BICYCLE, km = 15.0), // last week: ignored
            record(at(2026, 11, 30, 0, 1), mode = TransportMode.BICYCLE, km = 8.0),
            record(at(2026, 12, 1), mode = TransportMode.WALKING, km = 4.5),
        )
        assertEquals(12.5, weeklyChecklist(records, now, zone).item(ChecklistGoal.CYCLE_OR_WALK).current, 1e-9)
    }

    // --- checklist ---------------------------------------------------------------------------

    @Test
    fun checklist_allGoalsDone() {
        val now = at(2026, 12, 2)
        val t = at(2026, 12, 1)
        val records = listOf(
            record(t, mode = TransportMode.BICYCLE, km = 20.0, co2 = 3.0),
            record(t, EcoCategory.FOOD), record(t, EcoCategory.FOOD), record(t, EcoCategory.FOOD, co2 = 1.0),
            record(t, EcoCategory.WASTE), record(t, EcoCategory.WASTE),
            record(t, EcoCategory.WATER), record(t, EcoCategory.WATER), record(t, EcoCategory.WATER),
        )
        val checklist = weeklyChecklist(records, now, zone)
        assertTrue(checklist.items.all { it.progress.done })
        assertTrue(checklist.allDone)
    }

    @Test
    fun checklist_ignoresWaiting_nonEco_andOtherModes() {
        val now = at(2026, 12, 2)
        val t = at(2026, 12, 1)
        val records = listOf(
            record(t, mode = TransportMode.BICYCLE, km = 30.0, status = RecordStatus.WAITING), // not sent yet
            record(t, mode = TransportMode.PUBLIC_TRANSPORT, km = 30.0), // bus doesn't count as cycle/walk
            record(t, mode = null, km = 30.0), // older record without mode
            record(t, EcoCategory.FOOD, eco = false, co2 = 0.0),
        )
        val checklist = weeklyChecklist(records, now, zone)
        assertEquals(0.0, checklist.item(ChecklistGoal.CYCLE_OR_WALK).current, 0.0)
        assertEquals(0.0, checklist.item(ChecklistGoal.PLANT_MEALS).current, 0.0)
        assertFalse(checklist.allDone)
    }

    @Test
    fun progressFraction_isCapped() {
        assertEquals(0.5f, GoalProgress(10.0, 20.0).fraction)
        assertEquals(1f, GoalProgress(35.0, 20.0).fraction)
        assertTrue(GoalProgress(20.0, 20.0).done) // exactly the target counts
    }

    // --- badges ---------------------------------------------------------------------------------

    @Test
    fun cyclist_earnedAt100kmByBicycle_only() {
        val t = at(2026, 11, 1)
        val almost = List(3) { record(t, mode = TransportMode.BICYCLE, km = 33.0) } +
            record(t, mode = TransportMode.WALKING, km = 50.0)
        assertFalse(badges(almost, zone).of(Badge.CYCLIST).earned)
        assertEquals(99.0, badges(almost, zone).of(Badge.CYCLIST).progress.current, 1e-9)
        assertTrue(badges(almost, zone).of(Badge.WALKER).earned)

        val done = almost + record(t, mode = TransportMode.BICYCLE, km = 1.0)
        assertTrue(badges(done, zone).of(Badge.CYCLIST).earned)
    }

    @Test
    fun countBadges_andCo2Hero() {
        val t = at(2026, 10, 5)
        val records = List(20) { record(t, mode = TransportMode.PUBLIC_TRANSPORT, co2 = 2.5) } +
            List(10) { record(t, EcoCategory.WASTE, co2 = 0.0) }
        val states = badges(records, zone)
        assertTrue(states.of(Badge.COMMUTER).earned)
        assertTrue(states.of(Badge.RECYCLER).earned)
        assertTrue(states.of(Badge.CO2_HERO).earned) // 20 × 2.5 = 50 kg
        assertFalse(states.of(Badge.GREEN_EATER).earned)
    }

    @Test
    fun perfectWeek_countsWeeksWithFullChecklist() {
        fun fullWeek(t: Long) = listOf(
            record(t, mode = TransportMode.WALKING, km = 20.0, co2 = 5.0),
            record(t, EcoCategory.FOOD), record(t, EcoCategory.FOOD), record(t, EcoCategory.FOOD),
            record(t, EcoCategory.WASTE), record(t, EcoCategory.WASTE),
            record(t, EcoCategory.WATER), record(t, EcoCategory.WATER), record(t, EcoCategory.WATER),
        )
        val records = fullWeek(at(2026, 11, 4)) + fullWeek(at(2026, 11, 18)) + record(at(2026, 11, 25))
        assertEquals(2, perfectWeeks(records, zone))
        assertTrue(badges(records, zone).of(Badge.PERFECT_WEEK).earned)
        assertFalse(badges(emptyList(), zone).of(Badge.PERFECT_WEEK).earned)
    }

    @Test
    fun emptyHistory_nothingEarned() {
        assertTrue(badges(emptyList(), zone).none { it.earned })
        assertEquals(8, badges(emptyList(), zone).size)
        assertEquals(5, weeklyChecklist(emptyList(), at(2026, 12, 2), zone).items.size)
    }
}

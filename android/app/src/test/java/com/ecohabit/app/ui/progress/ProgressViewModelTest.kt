package com.ecohabit.app.ui.progress

import com.ecohabit.app.domain.AnalysisError
import com.ecohabit.app.domain.CoachOutcome
import com.ecohabit.app.domain.CoachPlan
import com.ecohabit.app.domain.CoachRepository
import com.ecohabit.app.domain.CoachSuggestion
import com.ecohabit.app.domain.EcoAnalysis
import com.ecohabit.app.domain.EcoCategory
import com.ecohabit.app.domain.HistoryRecord
import com.ecohabit.app.domain.HistoryRepository
import com.ecohabit.app.domain.RecordStatus
import com.ecohabit.app.domain.TransportMode
import com.ecohabit.app.domain.WaitingSave
import com.ecohabit.app.domain.progress.Badge
import com.ecohabit.app.domain.progress.ChecklistGoal
import com.ecohabit.app.domain.progress.WeeklyChecklist
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.TimeZone

@OptIn(ExperimentalCoroutinesApi::class)
class ProgressViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val zone = TimeZone.getTimeZone("UTC")
    private val now = 1_764_547_200_000L // 2025-12-01 00:00 UTC, a Monday

    private class FakeHistory : HistoryRepository {
        val records = MutableStateFlow<List<HistoryRecord>?>(null)
        override suspend fun add(inputText: String, distanceKm: Double?, analysis: EcoAnalysis, receivedAt: Long) = 0L
        override suspend fun addWaiting(inputText: String, distanceKm: Double?, savedAt: Long) = WaitingSave.Saved(0)
        override suspend fun completeWaiting(id: Long, analysis: EcoAnalysis, receivedAt: Long) = false
        override fun observeAll(): Flow<List<HistoryRecord>> = records.filterNotNull()
        override suspend fun get(id: Long): HistoryRecord? = null
        override suspend fun delete(id: Long) = false
        override suspend fun clear() = Unit
    }

    private val history = FakeHistory()

    /** Coach replacement: returns prepared outcomes, records the requests; a gate keeps a request in flight. */
    private class FakeCoach : CoachRepository {
        val outcomes = ArrayDeque<CoachOutcome>()
        val requests = mutableListOf<Pair<WeeklyChecklist, String>>()
        var gate: CompletableDeferred<Unit>? = null

        override suspend fun plan(checklist: WeeklyChecklist, language: String): CoachOutcome {
            requests += checklist to language
            gate?.await()
            return outcomes.removeFirst()
        }
    }

    private val coach = FakeCoach()

    private fun bike(id: Long, km: Double) = HistoryRecord(
        id, time = now + id * 60_000, inputText = "Cycled", distanceKm = km,
        analysis = EcoAnalysis(EcoCategory.TRANSPORT, true, km * 0.2, "tip", 1, TransportMode.BICYCLE),
        status = RecordStatus.COMPLETE,
    )

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun loading_thenContent_updatesWithHistory() = runTest(dispatcher) {
        val viewModel = ProgressViewModel(history, coach, clock = { now }, zone = { zone })
        val collector = launch { viewModel.uiState.collect {} }
        assertEquals(ProgressUiState.Loading, viewModel.uiState.value)

        history.records.value = listOf(bike(1, 12.0))
        var content = viewModel.uiState.value as ProgressUiState.Content
        assertEquals(12.0, content.checklist.items.single { it.goal == ChecklistGoal.CYCLE_OR_WALK }.progress.current, 1e-9)
        assertFalse(content.badges.single { it.badge == Badge.CYCLIST }.earned)
        assertEquals(0, content.earnedCount)

        history.records.value = listOf(bike(1, 12.0), bike(2, 88.0)) // new result saved -> recalculated
        content = viewModel.uiState.value as ProgressUiState.Content
        assertTrue(content.badges.single { it.badge == Badge.CYCLIST }.earned)
        assertTrue(content.earnedCount >= 1)

        history.records.value = emptyList() // history cleared -> badge locked again
        content = viewModel.uiState.value as ProgressUiState.Content
        assertEquals(0, content.earnedCount)
        collector.cancel()
    }

    // --- Weekly Eco Coach (Phase 6) --------------------------------------------------------------

    private val plan = CoachPlan(
        listOf(CoachSuggestion(ChecklistGoal.SAVE_WATER, "Showers", "Three short showers", 0.9)),
        summary = "Go", allGoalsDone = false, isFallback = false,
    )

    private fun ready(): ProgressViewModel {
        val viewModel = ProgressViewModel(history, coach, clock = { now }, zone = { zone }, language = { "uk" })
        history.records.value = listOf(bike(1, 12.0))
        return viewModel
    }

    @Test
    fun coach_idle_loading_success_withCurrentWeekAndLanguage() = runTest(dispatcher) {
        val viewModel = ready()
        val collector = launch { viewModel.uiState.collect {} }
        assertEquals(CoachUiState.Idle, viewModel.coachState.value)
        coach.gate = CompletableDeferred()
        coach.outcomes += CoachOutcome.Success(plan)

        viewModel.requestPlan()
        assertEquals(CoachUiState.Loading, viewModel.coachState.value)
        viewModel.requestPlan() // double tap while loading: ignored
        coach.gate!!.complete(Unit)

        assertEquals(CoachUiState.Success(plan), viewModel.coachState.value)
        assertEquals(1, coach.requests.size)
        val (checklist, language) = coach.requests.single()
        assertEquals(12.0, checklist.items.single { it.goal == ChecklistGoal.CYCLE_OR_WALK }.progress.current, 1e-9)
        assertEquals("uk", language)
        collector.cancel()
    }

    @Test
    fun coach_error_thenRetrySucceeds() = runTest(dispatcher) {
        val viewModel = ready()
        val collector = launch { viewModel.uiState.collect {} }
        coach.outcomes += CoachOutcome.Failure(AnalysisError.NoConnection)
        coach.outcomes += CoachOutcome.Success(plan)

        viewModel.requestPlan()
        assertEquals(CoachUiState.Error(AnalysisError.NoConnection), viewModel.coachState.value)
        viewModel.requestPlan() // Retry
        assertEquals(CoachUiState.Success(plan), viewModel.coachState.value)
        collector.cancel()
    }

    @Test
    fun coach_allGoalsDone_isNoResultState() = runTest(dispatcher) {
        val viewModel = ready()
        val collector = launch { viewModel.uiState.collect {} }
        coach.outcomes += CoachOutcome.Success(plan.copy(suggestions = emptyList(), summary = "All done!", allGoalsDone = true))

        viewModel.requestPlan()
        assertEquals(CoachUiState.AllDone("All done!"), viewModel.coachState.value)
        collector.cancel()
    }

    @Test
    fun coach_beforeProgressIsLoaded_doesNothing() = runTest(dispatcher) {
        val viewModel = ProgressViewModel(history, coach, clock = { now }, zone = { zone })
        viewModel.requestPlan()
        assertEquals(CoachUiState.Idle, viewModel.coachState.value)
        assertTrue(coach.requests.isEmpty())
    }
}

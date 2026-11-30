package com.ecohabit.app.ui.analyze

import com.ecohabit.app.data.EcoRepository
import com.ecohabit.app.domain.AnalysisError
import com.ecohabit.app.domain.AnalysisOutcome
import com.ecohabit.app.domain.EcoAnalysis
import com.ecohabit.app.domain.EcoCategory
import com.ecohabit.app.domain.HistoryRecord
import com.ecohabit.app.domain.HistoryRepository
import com.ecohabit.app.domain.RecordStatus
import com.ecohabit.app.domain.TransportMode
import com.ecohabit.app.domain.progress.Badge
import com.ecohabit.app.domain.WaitingSave
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AnalyzeViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    /** Repository replacement: returns prepared outcomes and remembers the texts it got. */
    private class FakeRepository : EcoRepository {
        val outcomes = ArrayDeque<AnalysisOutcome>()
        val requests = mutableListOf<String>()
        var gate: CompletableDeferred<Unit>? = null // lets a test keep a request "in progress"

        val distances = mutableListOf<String>()

        override suspend fun analyze(text: String, distance: String): AnalysisOutcome {
            requests += text
            distances += distance
            gate?.await()
            return outcomes.removeFirst()
        }
    }

    /** History replacement: remembers what was saved; can be made to fail. */
    private class FakeHistory : HistoryRepository {
        data class Saved(val text: String, val distanceKm: Double?, val analysis: EcoAnalysis, val receivedAt: Long)

        val saved = mutableListOf<Saved>()
        var failWith: Exception? = null

        override suspend fun add(inputText: String, distanceKm: Double?, analysis: EcoAnalysis, receivedAt: Long): Long {
            failWith?.let { throw it }
            saved += Saved(inputText, distanceKm, analysis, receivedAt)
            return saved.size.toLong()
        }

        data class Waiting(val text: String, val distanceKm: Double?, val savedAt: Long)

        val waiting = mutableListOf<Waiting>()
        var waitingGate: CompletableDeferred<Unit>? = null
        var failWaitingWith: Exception? = null

        override suspend fun addWaiting(inputText: String, distanceKm: Double?, savedAt: Long): WaitingSave {
            waitingGate?.await()
            failWaitingWith?.let { throw it }
            val existing = waiting.indexOfFirst { it.text == inputText && it.distanceKm == distanceKm }
            if (existing >= 0) return WaitingSave.AlreadyWaiting(existing.toLong() + 1)
            waiting += Waiting(inputText, distanceKm, savedAt)
            return WaitingSave.Saved(waiting.size.toLong())
        }

        override suspend fun completeWaiting(id: Long, analysis: EcoAnalysis, receivedAt: Long) = false
        /** The saved successes as history records (enough for the badge calculation). */
        override fun observeAll(): Flow<List<HistoryRecord>> = flow {
            emit(
                saved.mapIndexed { i, s ->
                    HistoryRecord(i + 1L, s.receivedAt, s.text, s.distanceKm, s.analysis, RecordStatus.COMPLETE)
                },
            )
        }

        override suspend fun get(id: Long): HistoryRecord? = null
        override suspend fun delete(id: Long) = false
        override suspend fun clear() = Unit
    }

    private val repository = FakeRepository()
    private val history = FakeHistory()
    private val warnings = mutableListOf<String>()
    private lateinit var viewModel: AnalyzeViewModel

    private val transport = EcoAnalysis(EcoCategory.TRANSPORT, true, 0.5, "Tip 1", 10)
    private val water = EcoAnalysis(EcoCategory.WATER, true, 0.05, "Tip 2", 20)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        viewModel = AnalyzeViewModel(repository, history, clock = { 1_700_000_000_000 }, logWarning = { msg, _ -> warnings += msg })
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun startsInIdleState() {
        assertEquals(AnalyzeUiState(input = "", status = AnalyzeStatus.Idle), viewModel.uiState.value)
    }

    @Test
    fun analyze_showsLoadingThenSuccess() = runTest(dispatcher) {
        repository.outcomes += AnalysisOutcome.Success(transport)
        viewModel.onInputChange("Cycled to work")

        viewModel.analyze()
        assertEquals(AnalyzeStatus.Loading, viewModel.uiState.value.status)

        advanceUntilIdle()
        assertEquals(AnalyzeStatus.Success(transport), viewModel.uiState.value.status)
        assertEquals(listOf("Cycled to work"), repository.requests)
    }

    @Test
    fun analyze_showsError_andRetryShowsNewResult() = runTest(dispatcher) {
        repository.outcomes += AnalysisOutcome.Failure(AnalysisError.NoConnection)
        repository.outcomes += AnalysisOutcome.Success(water)
        viewModel.onInputChange("Short shower")

        viewModel.analyze()
        advanceUntilIdle()
        val error = viewModel.uiState.value.status as AnalyzeStatus.Error
        assertEquals(AnalysisError.NoConnection, error.error)
        assertTrue(error.canRetry)

        viewModel.retry()
        advanceUntilIdle()
        assertEquals(AnalyzeStatus.Success(water), viewModel.uiState.value.status)
        assertEquals(2, repository.requests.size)
    }

    @Test
    fun repeatedAnalyze_withNewText_showsNewResult() = runTest(dispatcher) {
        repository.outcomes += AnalysisOutcome.Success(transport)
        repository.outcomes += AnalysisOutcome.Success(water)

        viewModel.onInputChange("Cycled to work")
        viewModel.analyze()
        advanceUntilIdle()
        viewModel.onInputChange("Short shower")
        viewModel.analyze()
        advanceUntilIdle()

        assertEquals(AnalyzeStatus.Success(water), viewModel.uiState.value.status)
        assertEquals(listOf("Cycled to work", "Short shower"), repository.requests)
    }

    @Test
    fun inputErrors_cannotBeRetried() {
        assertFalse(AnalyzeStatus.Error(AnalysisError.EmptyInput).canRetry)
        assertFalse(AnalyzeStatus.Error(AnalysisError.TooLong).canRetry)
        assertTrue(AnalyzeStatus.Error(AnalysisError.Timeout).canRetry)
        assertTrue(AnalyzeStatus.Error(AnalysisError.Server(502, "AI_ERROR", "x")).canRetry)
    }

    @Test
    fun secondTapWhileLoading_isIgnored() = runTest(dispatcher) {
        repository.gate = CompletableDeferred()
        repository.outcomes += AnalysisOutcome.Success(transport)
        viewModel.onInputChange("Cycled to work")

        viewModel.analyze()
        advanceUntilIdle()
        viewModel.analyze() // still loading
        advanceUntilIdle()
        assertEquals(1, repository.requests.size)

        repository.gate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(AnalyzeStatus.Success(transport), viewModel.uiState.value.status)
    }

    // --- optional distance (Plan B step 6) -------------------------------------------

    @Test
    fun analyze_passesDistanceToRepository() = runTest(dispatcher) {
        repository.outcomes += AnalysisOutcome.Success(transport)
        viewModel.onInputChange("Cycled to work")
        viewModel.onDistanceChange("5")

        viewModel.analyze()
        advanceUntilIdle()

        assertEquals(listOf("Cycled to work"), repository.requests)
        assertEquals(listOf("5"), repository.distances)
        assertEquals("5", viewModel.uiState.value.distanceInput)
    }

    @Test
    fun retry_reusesDistance() = runTest(dispatcher) {
        repository.outcomes += AnalysisOutcome.Failure(AnalysisError.Timeout)
        repository.outcomes += AnalysisOutcome.Success(transport)
        viewModel.onInputChange("Cycled to work")
        viewModel.onDistanceChange("12,5")

        viewModel.analyze()
        advanceUntilIdle()
        viewModel.retry()
        advanceUntilIdle()

        assertEquals(listOf("12,5", "12,5"), repository.distances)
        assertEquals(AnalyzeStatus.Success(transport), viewModel.uiState.value.status)
    }

    @Test
    fun invalidDistance_cannotBeRetried() {
        assertFalse(AnalyzeStatus.Error(AnalysisError.InvalidDistance).canRetry)
    }

    // --- saving to the local history (Phase 4, step 3) -----------------------------------

    @Test
    fun success_isSavedWithTrimmedTextDistanceResultAndTime() = runTest(dispatcher) {
        repository.outcomes += AnalysisOutcome.Success(transport)
        viewModel.onInputChange("  Cycled to work  ")
        viewModel.onDistanceChange("2,5")

        viewModel.analyze()
        advanceUntilIdle()

        assertEquals(listOf(FakeHistory.Saved("Cycled to work", 2.5, transport, 1_700_000_000_000)), history.saved)
        assertEquals(AnalyzeStatus.Success(transport, savedToHistory = true), viewModel.uiState.value.status)
    }

    @Test
    fun success_withoutDistance_savesNullDistance() = runTest(dispatcher) {
        repository.outcomes += AnalysisOutcome.Success(water)
        viewModel.onInputChange("Short shower")

        viewModel.analyze()
        advanceUntilIdle()

        assertEquals(null, history.saved.single().distanceKm)
    }

    @Test
    fun failures_areNeverSaved() = runTest(dispatcher) {
        val errors = listOf(
            AnalysisError.EmptyInput, AnalysisError.TooLong, AnalysisError.InvalidDistance,
            AnalysisError.NoConnection, AnalysisError.Timeout, AnalysisError.InvalidResponse,
            AnalysisError.Unknown, AnalysisError.Server(502, "AI_ERROR", "AI service is temporarily unavailable."),
        )
        errors.forEach { repository.outcomes += AnalysisOutcome.Failure(it) }
        viewModel.onInputChange("Cycled to work")

        repeat(errors.size) {
            viewModel.analyze()
            advanceUntilIdle()
        }

        assertEquals(errors.size, repository.requests.size)
        assertTrue(history.saved.isEmpty())
    }

    @Test
    fun repeatedSuccesses_createSeparateRecords() = runTest(dispatcher) {
        repository.outcomes += AnalysisOutcome.Success(transport)
        repository.outcomes += AnalysisOutcome.Success(water)
        viewModel.onInputChange("Cycled to work")
        viewModel.analyze()
        advanceUntilIdle()
        viewModel.onInputChange("Short shower")
        viewModel.analyze()
        advanceUntilIdle()

        assertEquals(listOf("Cycled to work", "Short shower"), history.saved.map { it.text })
    }

    @Test
    fun saveFailure_stillShowsResult_andDoesNotCrash() = runTest(dispatcher) {
        history.failWith = IllegalStateException("disk full")
        repository.outcomes += AnalysisOutcome.Success(transport)
        viewModel.onInputChange("Cycled to work")

        viewModel.analyze()
        advanceUntilIdle()

        assertEquals(AnalyzeStatus.Success(transport, savedToHistory = false), viewModel.uiState.value.status)
        assertEquals(listOf("Could not save the result to history"), warnings)
    }

    // --- Save for later (Phase 4 Advanced, step 3) ---------------------------------------------

    private suspend fun kotlinx.coroutines.test.TestScope.failWith(error: AnalysisError, text: String = "  Cycled to work  ", distance: String = "8") {
        repository.outcomes += AnalysisOutcome.Failure(error)
        viewModel.onInputChange(text)
        viewModel.onDistanceChange(distance)
        viewModel.analyze()
        advanceUntilIdle()
    }

    private val errorStatus get() = viewModel.uiState.value.status as AnalyzeStatus.Error

    @Test
    fun noConnection_canBeSavedForLater_asWaiting() = runTest(dispatcher) {
        failWith(AnalysisError.NoConnection)
        assertTrue(errorStatus.canSaveForLater)

        viewModel.onInputChange("edited after the error") // must not change what is saved
        viewModel.saveForLater()
        advanceUntilIdle()

        assertEquals(listOf(FakeHistory.Waiting("Cycled to work", 8.0, 1_700_000_000_000)), history.waiting)
        assertTrue(history.saved.isEmpty()) // never saved as a complete result
        assertEquals(SaveForLater.Saved, errorStatus.saveForLater)
    }

    @Test
    fun otherErrors_cannotBeSavedForLater() = runTest(dispatcher) {
        val others = listOf(
            AnalysisError.Timeout, AnalysisError.InvalidResponse, AnalysisError.Unknown, AnalysisError.EmptyInput,
            AnalysisError.InvalidDistance, AnalysisError.Server(503, "AI_BUSY", "busy"),
        )
        for (error in others) {
            failWith(error)
            assertFalse(errorStatus.canSaveForLater)
            viewModel.saveForLater() // ignored
            advanceUntilIdle()
        }
        assertTrue(history.waiting.isEmpty())
    }

    @Test
    fun sameRequestTwice_isNotDuplicated() = runTest(dispatcher) {
        failWith(AnalysisError.NoConnection)
        viewModel.saveForLater()
        advanceUntilIdle()
        failWith(AnalysisError.NoConnection) // same text and distance again
        viewModel.saveForLater()
        advanceUntilIdle()

        assertEquals(1, history.waiting.size)
        assertEquals(SaveForLater.AlreadyWaiting, errorStatus.saveForLater)
    }

    @Test
    fun doubleTap_savesOnce() = runTest(dispatcher) {
        failWith(AnalysisError.NoConnection)
        history.waitingGate = CompletableDeferred()

        viewModel.saveForLater()
        advanceUntilIdle()
        assertEquals(SaveForLater.Saving, errorStatus.saveForLater)
        viewModel.saveForLater() // second tap while saving
        history.waitingGate!!.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, history.waiting.size)
        assertEquals(SaveForLater.Saved, errorStatus.saveForLater)
    }

    @Test
    fun saveForLaterFailure_isShown_noCrash() = runTest(dispatcher) {
        failWith(AnalysisError.NoConnection)
        history.failWaitingWith = IllegalStateException("disk full")

        viewModel.saveForLater()
        advanceUntilIdle()

        assertEquals(SaveForLater.Failed, errorStatus.saveForLater)
        assertEquals(listOf("Could not save the request for later"), warnings)
    }

    // --- "New badge" on the result card (progress feature, step 5) ------------------------------

    private fun bike(co2: Double = 1.0) = EcoAnalysis(EcoCategory.TRANSPORT, true, co2, "Tip", 10, TransportMode.BICYCLE)

    private suspend fun kotlinx.coroutines.test.TestScope.analyzeOk(analysis: EcoAnalysis, km: String) {
        repository.outcomes += AnalysisOutcome.Success(analysis)
        viewModel.onInputChange("Cycled to university")
        viewModel.onDistanceChange(km)
        viewModel.analyze()
        advanceUntilIdle()
    }

    private val successStatus get() = viewModel.uiState.value.status as AnalyzeStatus.Success

    @Test
    fun resultThatCrossesTheThreshold_showsNewBadge_once() = runTest(dispatcher) {
        analyzeOk(bike(), "60")
        assertEquals(emptyList<Badge>(), successStatus.newBadges) // 60 / 100 km

        analyzeOk(bike(), "45")
        assertEquals(listOf(Badge.CYCLIST), successStatus.newBadges) // 105 km: just earned

        analyzeOk(bike(), "10")
        assertEquals(emptyList<Badge>(), successStatus.newBadges) // already earned before
    }

    @Test
    fun saveFailure_showsNoNewBadge() = runTest(dispatcher) {
        history.failWith = IllegalStateException("disk full")
        analyzeOk(bike(co2 = 60.0), "150")
        assertEquals(emptyList<Badge>(), successStatus.newBadges)
    }
}

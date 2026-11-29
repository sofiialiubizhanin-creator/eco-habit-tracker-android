package com.ecohabit.app.ui.analyze

import com.ecohabit.app.data.EcoRepository
import com.ecohabit.app.domain.AnalysisError
import com.ecohabit.app.domain.AnalysisOutcome
import com.ecohabit.app.domain.EcoAnalysis
import com.ecohabit.app.domain.EcoCategory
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

    private val repository = FakeRepository()
    private lateinit var viewModel: AnalyzeViewModel

    private val transport = EcoAnalysis(EcoCategory.TRANSPORT, true, 0.5, "Tip 1", 10)
    private val water = EcoAnalysis(EcoCategory.WATER, true, 0.05, "Tip 2", 20)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        viewModel = AnalyzeViewModel(repository)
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
}

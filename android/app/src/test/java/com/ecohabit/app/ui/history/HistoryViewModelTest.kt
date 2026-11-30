package com.ecohabit.app.ui.history

import com.ecohabit.app.data.EcoRepository
import com.ecohabit.app.domain.AnalysisError
import com.ecohabit.app.domain.AnalysisOutcome
import com.ecohabit.app.domain.EcoAnalysis
import com.ecohabit.app.domain.EcoCategory
import com.ecohabit.app.domain.HistoryRecord
import com.ecohabit.app.domain.HistoryRepository
import com.ecohabit.app.domain.RecordStatus
import com.ecohabit.app.domain.WaitingSave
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    /** null = the database hasn't answered yet. Remembers deletions. */
    private class FakeHistory : HistoryRepository {
        val records = MutableStateFlow<List<HistoryRecord>?>(null)
        val deleted = mutableListOf<Long>()
        var cleared = 0

        override suspend fun add(inputText: String, distanceKm: Double?, analysis: EcoAnalysis, receivedAt: Long) = 0L
        override suspend fun addWaiting(inputText: String, distanceKm: Double?, savedAt: Long) = WaitingSave.Saved(0)
        val completed = mutableListOf<Pair<Long, Long>>() // id to receivedAt

        override suspend fun completeWaiting(id: Long, analysis: EcoAnalysis, receivedAt: Long): Boolean {
            val list = records.value.orEmpty()
            val target = list.firstOrNull { it.id == id && it.status == RecordStatus.WAITING } ?: return false
            completed += id to receivedAt
            records.value = list.map {
                if (it.id == target.id) it.copy(analysis = analysis, status = RecordStatus.COMPLETE, time = receivedAt) else it
            }
            return true
        }
        override fun observeAll(): Flow<List<HistoryRecord>> = records.filterNotNull()
        override suspend fun get(id: Long): HistoryRecord? = records.value?.firstOrNull { it.id == id }
        override suspend fun delete(id: Long): Boolean {
            deleted += id
            val before = records.value.orEmpty()
            records.value = before.filterNot { it.id == id }
            return before.size != records.value!!.size
        }
        override suspend fun clear() {
            cleared++
            records.value = emptyList()
        }
    }

    private val history = FakeHistory()

    /** Backend replacement for sending: returns prepared outcomes; a gate keeps a request "in flight". */
    private class FakeNetwork : EcoRepository {
        val outcomes = ArrayDeque<AnalysisOutcome>()
        val calls = mutableListOf<Pair<String, String>>()
        var gate: CompletableDeferred<Unit>? = null

        override suspend fun analyze(text: String, distance: String): AnalysisOutcome {
            calls += text to distance
            gate?.await()
            return outcomes.removeFirst()
        }
    }

    private val network = FakeNetwork()

    private fun record(id: Long, text: String) = HistoryRecord(
        id, time = id * 1000, inputText = text, distanceKm = null,
        analysis = EcoAnalysis(EcoCategory.WATER, true, 0.1, "Tip", 10), status = RecordStatus.COMPLETE,
    )

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun loading_thenEmpty_thenContent_thenEmptyAgain() = runTest(dispatcher) {
        val viewModel = HistoryViewModel(history, network, clock = { 99_000 })
        val collector = launch { viewModel.uiState.collect {} } // the screen is visible

        assertEquals(HistoryUiState.Loading, viewModel.uiState.value)

        history.records.value = emptyList()
        assertEquals(HistoryUiState.Empty, viewModel.uiState.value)

        val list = listOf(record(2, "newer"), record(1, "older"))
        history.records.value = list
        assertEquals(HistoryUiState.Content(list), viewModel.uiState.value)

        history.records.value = emptyList() // e.g. after "Clear history"
        assertEquals(HistoryUiState.Empty, viewModel.uiState.value)
        collector.cancel()
    }

    // --- details and deleting (Phase 4, step 5) --------------------------------------------

    private fun viewModelWith(vararg list: HistoryRecord): HistoryViewModel {
        history.records.value = list.toList()
        return HistoryViewModel(history, network, clock = { 99_000 })
    }

    @Test
    fun open_showsTheRecord_closeReturnsToList() = runTest(dispatcher) {
        val target = record(2, "Walked to uni")
        val viewModel = viewModelWith(record(1, "other"), target)

        viewModel.open(2)
        assertEquals(target, viewModel.openRecord.value)

        viewModel.closeDetails()
        assertNull(viewModel.openRecord.value)
    }

    @Test
    fun open_missingRecord_showsNothing() = runTest(dispatcher) {
        val viewModel = viewModelWith(record(1, "a"))
        viewModel.open(99)
        assertNull(viewModel.openRecord.value)
    }

    @Test
    fun delete_needsConfirmation() = runTest(dispatcher) {
        val viewModel = viewModelWith(record(1, "a"), record(2, "b"))
        viewModel.open(2)

        viewModel.requestDelete(2)
        assertEquals(PendingConfirmation.DeleteOne(2), viewModel.pendingConfirmation.value)
        assertTrue(history.deleted.isEmpty()) // nothing deleted before the user confirms

        viewModel.confirm()
        assertEquals(listOf(2L), history.deleted)
        assertNull(viewModel.pendingConfirmation.value)
        assertNull(viewModel.openRecord.value) // details of the deleted record are closed
        assertEquals(listOf(1L), history.records.value!!.map { it.id })
    }

    @Test
    fun cancel_keepsEverything() = runTest(dispatcher) {
        val viewModel = viewModelWith(record(1, "a"))

        viewModel.requestDelete(1)
        viewModel.cancelConfirmation()
        viewModel.requestClearAll()
        viewModel.cancelConfirmation()
        viewModel.confirm() // nothing pending any more: must do nothing

        assertTrue(history.deleted.isEmpty())
        assertEquals(0, history.cleared)
        assertNull(viewModel.pendingConfirmation.value)
    }

    @Test
    fun clearAll_needsConfirmation() = runTest(dispatcher) {
        val viewModel = viewModelWith(record(1, "a"), record(2, "b"))
        val collector = launch { viewModel.uiState.collect {} }

        viewModel.requestClearAll()
        assertEquals(PendingConfirmation.ClearAll, viewModel.pendingConfirmation.value)
        assertEquals(0, history.cleared)

        viewModel.confirm()
        assertEquals(1, history.cleared)
        assertEquals(HistoryUiState.Empty, viewModel.uiState.value)
        collector.cancel()
    }

    // --- sending waiting requests (Phase 4 Advanced, step 4) ---------------------------------

    private fun waiting(id: Long, text: String, distanceKm: Double? = null) = HistoryRecord(
        id, time = id * 1000, inputText = text, distanceKm = distanceKm, analysis = null, status = RecordStatus.WAITING,
    )

    private val result = EcoAnalysis(EcoCategory.TRANSPORT, true, 1.2, "Keep cycling", 900)

    @Test
    fun send_success_completesRecord_withNewTime() = runTest(dispatcher) {
        val viewModel = viewModelWith(waiting(5, "Cycled to work", distanceKm = 8.0))
        network.outcomes += AnalysisOutcome.Success(result)
        viewModel.open(5)

        viewModel.send(5)

        assertEquals(listOf("Cycled to work" to "8"), network.calls) // the saved text and distance are sent
        assertEquals(listOf(5L to 99_000L), history.completed) // processing time = now
        assertEquals(SendFeedback(5, error = null), viewModel.sendFeedback.value)
        assertEquals(RecordStatus.COMPLETE, viewModel.openRecord.value!!.status) // details show the new state
        assertTrue(viewModel.sending.value.isEmpty())
    }

    @Test
    fun send_failure_keepsWaiting_andCanBeRetried() = runTest(dispatcher) {
        val viewModel = viewModelWith(waiting(5, "Cycled to work"))
        network.outcomes += AnalysisOutcome.Failure(AnalysisError.NoConnection)
        network.outcomes += AnalysisOutcome.Success(result)

        viewModel.send(5)
        assertEquals(SendFeedback(5, AnalysisError.NoConnection), viewModel.sendFeedback.value)
        assertTrue(history.completed.isEmpty())
        assertEquals(RecordStatus.WAITING, history.records.value!!.single().status)
        assertTrue(viewModel.sending.value.isEmpty()) // Send is available again

        viewModel.send(5) // second try after the connection is back
        assertEquals(listOf(5L to 99_000L), history.completed)
        assertEquals(2, network.calls.size)
    }

    @Test
    fun doubleTap_sendsOnlyOnce() = runTest(dispatcher) {
        val viewModel = viewModelWith(waiting(5, "Cycled to work"))
        network.gate = CompletableDeferred()
        network.outcomes += AnalysisOutcome.Success(result)

        viewModel.send(5)
        assertEquals(setOf(5L), viewModel.sending.value) // in flight: button disabled
        viewModel.send(5) // second tap
        viewModel.send(5) // third tap
        network.gate!!.complete(Unit)

        assertEquals(1, network.calls.size)
        assertEquals(1, history.completed.size)
        assertTrue(viewModel.sending.value.isEmpty())
    }

    @Test
    fun send_completeRecord_doesNothing() = runTest(dispatcher) {
        val viewModel = viewModelWith(record(1, "already done"))
        viewModel.send(1)
        assertTrue(network.calls.isEmpty())
        assertNull(viewModel.sendFeedback.value)
    }

    @Test
    fun differentRecords_canBeSentAtTheSameTime() = runTest(dispatcher) {
        val viewModel = viewModelWith(waiting(5, "a"), waiting(6, "b"))
        network.gate = CompletableDeferred()
        network.outcomes += AnalysisOutcome.Success(result)
        network.outcomes += AnalysisOutcome.Success(result)

        viewModel.send(5)
        viewModel.send(6)
        assertEquals(setOf(5L, 6L), viewModel.sending.value)
        network.gate!!.complete(Unit)

        assertEquals(listOf(5L, 6L), history.completed.map { it.first })
    }
}

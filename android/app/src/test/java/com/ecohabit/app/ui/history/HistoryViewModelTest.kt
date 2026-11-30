package com.ecohabit.app.ui.history

import com.ecohabit.app.domain.EcoAnalysis
import com.ecohabit.app.domain.EcoCategory
import com.ecohabit.app.domain.HistoryRecord
import com.ecohabit.app.domain.HistoryRepository
import com.ecohabit.app.domain.RecordStatus
import com.ecohabit.app.domain.WaitingSave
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
        val viewModel = HistoryViewModel(history)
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
        return HistoryViewModel(history)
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
}

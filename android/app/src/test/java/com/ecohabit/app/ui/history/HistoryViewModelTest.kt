package com.ecohabit.app.ui.history

import com.ecohabit.app.domain.EcoAnalysis
import com.ecohabit.app.domain.EcoCategory
import com.ecohabit.app.domain.HistoryRecord
import com.ecohabit.app.domain.HistoryRepository
import com.ecohabit.app.domain.RecordStatus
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
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    /** null = the database hasn't answered yet. */
    private class FakeHistory : HistoryRepository {
        val records = MutableStateFlow<List<HistoryRecord>?>(null)
        override suspend fun add(inputText: String, distanceKm: Double?, analysis: EcoAnalysis, receivedAt: Long) = 0L
        override fun observeAll(): Flow<List<HistoryRecord>> = records.filterNotNull()
        override suspend fun get(id: Long): HistoryRecord? = null
        override suspend fun delete(id: Long) = false
        override suspend fun clear() = Unit
    }

    private val history = FakeHistory()

    private fun record(id: Long, text: String) = HistoryRecord(
        id, receivedAt = id * 1000, inputText = text, distanceKm = null,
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
}

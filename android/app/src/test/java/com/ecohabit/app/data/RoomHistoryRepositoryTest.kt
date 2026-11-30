package com.ecohabit.app.data

import com.ecohabit.app.data.local.HistoryDao
import com.ecohabit.app.data.local.HistoryEntity
import com.ecohabit.app.domain.EcoAnalysis
import com.ecohabit.app.domain.EcoCategory
import com.ecohabit.app.domain.RecordStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Repository logic and mapping, with an in-memory fake DAO (Room itself is tested by HistoryDaoTest). */
class RoomHistoryRepositoryTest {

    private class FakeDao : HistoryDao {
        private val rows = MutableStateFlow<List<HistoryEntity>>(emptyList())
        private var nextId = 1L

        override suspend fun insert(record: HistoryEntity): Long {
            val id = nextId++
            rows.value = rows.value + record.copy(id = id)
            return id
        }

        override fun observeAll(): Flow<List<HistoryEntity>> = rows.map { list ->
            list.sortedWith(compareByDescending<HistoryEntity> { it.completedAt ?: it.createdAt }.thenByDescending { it.id })
        }

        override suspend fun getById(id: Long) = rows.value.firstOrNull { it.id == id }

        override suspend fun findWaiting(inputText: String, distanceKm: Double?) =
            rows.value.firstOrNull { it.status == "WAITING" && it.inputText == inputText && it.distanceKm == distanceKm }

        override suspend fun completeWaiting(
            id: Long, category: String, isEcoAction: Boolean, co2SavedKg: Double, tip: String,
            processingTimeMs: Long, completedAt: Long,
        ): Int {
            val row = rows.value.firstOrNull { it.id == id && it.status == "WAITING" } ?: return 0
            rows.value = rows.value.map {
                if (it.id != row.id) it else it.copy(
                    status = "COMPLETE", category = category, isEcoAction = isEcoAction, co2SavedKg = co2SavedKg,
                    tip = tip, processingTimeMs = processingTimeMs, completedAt = completedAt,
                )
            }
            return 1
        }

        override suspend fun deleteById(id: Long): Int {
            val before = rows.value.size
            rows.value = rows.value.filterNot { it.id == id }
            return before - rows.value.size
        }

        override suspend fun deleteAll(): Int {
            val count = rows.value.size
            rows.value = emptyList()
            return count
        }
    }

    private val dao = FakeDao()
    private val repository = RoomHistoryRepository(dao)
    private val analysis = EcoAnalysis(EcoCategory.TRANSPORT, true, 0.85, "Keep cycling!", 1240)

    @Test
    fun add_storesAllFieldsWithStatusComplete() = runTest {
        val id = repository.add("Cycled to work", 5.0, analysis, receivedAt = 1_700_000_000_000)

        val row = dao.getById(id)!!
        assertEquals("Cycled to work", row.inputText)
        assertEquals(5.0, row.distanceKm!!, 0.0)
        assertEquals("transport", row.category)
        assertEquals(0.85, row.co2SavedKg!!, 0.0)
        assertEquals("COMPLETE", row.status)
        assertEquals(1_700_000_000_000, row.createdAt)
        assertEquals(1_700_000_000_000L, row.completedAt)
    }

    @Test
    fun get_returnsSameDataAsSaved() = runTest {
        val id = repository.add("Short shower", null, analysis, receivedAt = 42)

        val record = repository.get(id)!!
        assertEquals(id, record.id)
        assertEquals(42L, record.receivedAt)
        assertEquals("Short shower", record.inputText)
        assertNull(record.distanceKm)
        assertEquals(analysis, record.analysis)
        assertEquals(RecordStatus.COMPLETE, record.status)
    }

    @Test
    fun get_unknownId_isNull() = runTest {
        assertNull(repository.get(999))
    }

    @Test
    fun observeAll_isNewestFirst_andEmptyAtStart() = runTest {
        assertTrue(repository.observeAll().first().isEmpty())
        repository.add("first", null, analysis, receivedAt = 1)
        repository.add("third", null, analysis, receivedAt = 3)
        repository.add("second", null, analysis, receivedAt = 2)
        assertEquals(listOf("third", "second", "first"), repository.observeAll().first().map { it.inputText })
    }

    @Test
    fun delete_removesOne_andReportsWhetherItExisted() = runTest {
        val keep = repository.add("keep", null, analysis, receivedAt = 1)
        val remove = repository.add("remove", null, analysis, receivedAt = 2)

        assertTrue(repository.delete(remove))
        assertFalse(repository.delete(remove))
        assertEquals(listOf(keep), repository.observeAll().first().map { it.id })
    }

    @Test
    fun clear_removesEverything() = runTest {
        repository.add("a", null, analysis, receivedAt = 1)
        repository.add("b", null, analysis, receivedAt = 2)
        repository.clear()
        assertTrue(repository.observeAll().first().isEmpty())
    }

    @Test
    fun unknownValuesInDatabase_fallBackSafely() {
        val row = newEntity("x", null, analysis, 1).copy(category = "space", status = "SOMETHING")
        val record = row.toDomain()!!
        assertEquals(EcoCategory.OTHER, record.analysis.category)
        assertEquals(RecordStatus.COMPLETE, record.status)
    }

    // --- schema v2 (Phase 4 Advanced, step 1) ------------------------------------------------

    @Test
    fun rowWithoutResult_isNotShownYet() = runTest {
        dao.insert(waitingRow("Cycled to work", createdAt = 5))
        repository.add("Short shower", null, analysis, receivedAt = 1)
        assertEquals(listOf("Short shower"), repository.observeAll().first().map { it.inputText })
    }

    @Test
    fun receivedAt_usesCompletedAt() {
        val row = newEntity("x", null, analysis, receivedAt = 10).copy(createdAt = 3, completedAt = 10)
        assertEquals(10L, row.toDomain()!!.receivedAt)
    }

    @Test
    fun completeWaiting_onlyOnce_andNeverOverwritesComplete() = runTest {
        val waiting = dao.insert(waitingRow("Cycled to work", createdAt = 5))
        val complete = repository.add("Short shower", null, analysis, receivedAt = 1)

        assertEquals(1, dao.completeWaiting(waiting, "transport", true, 0.8, "Tip", 900, completedAt = 20))
        assertEquals(0, dao.completeWaiting(waiting, "water", true, 9.9, "Other", 1, completedAt = 30))
        assertEquals(0, dao.completeWaiting(complete, "water", true, 9.9, "Other", 1, completedAt = 30))

        assertEquals(0.8, dao.getById(waiting)!!.co2SavedKg!!, 0.0)
        assertEquals(0.85, dao.getById(complete)!!.co2SavedKg!!, 0.0)
    }

    private fun waitingRow(text: String, createdAt: Long, distance: Double? = null) = HistoryEntity(
        createdAt = createdAt, inputText = text, distanceKm = distance, category = null, isEcoAction = null,
        co2SavedKg = null, tip = null, processingTimeMs = null, status = "WAITING", completedAt = null,
    )
}

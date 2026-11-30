package com.ecohabit.app.data

import com.ecohabit.app.data.local.HistoryDao
import com.ecohabit.app.data.local.HistoryEntity
import com.ecohabit.app.domain.EcoAnalysis
import com.ecohabit.app.domain.EcoCategory
import com.ecohabit.app.domain.RecordStatus
import com.ecohabit.app.domain.TransportMode
import com.ecohabit.app.domain.WaitingSave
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
            processingTimeMs: Long, completedAt: Long, transportMode: String?,
        ): Int {
            val row = rows.value.firstOrNull { it.id == id && it.status == "WAITING" } ?: return 0
            rows.value = rows.value.map {
                if (it.id != row.id) it else it.copy(
                    status = "COMPLETE", category = category, isEcoAction = isEcoAction, co2SavedKg = co2SavedKg,
                    tip = tip, processingTimeMs = processingTimeMs, completedAt = completedAt,
                    transportMode = transportMode,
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
        assertEquals(42L, record.time)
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
        // unknown category in a complete row -> shown as "Other"
        val unknownCategory = newEntity("x", null, analysis, 1).copy(category = "space").toDomain()
        assertEquals(EcoCategory.OTHER, unknownCategory.analysis!!.category)
        assertEquals(RecordStatus.COMPLETE, unknownCategory.status)
        // unknown status -> never shown as a completed result
        val unknownStatus = newEntity("x", null, analysis, 1).copy(status = "SOMETHING").toDomain()
        assertEquals(RecordStatus.WAITING, unknownStatus.status)
        assertNull(unknownStatus.analysis)
    }

    // --- schema v2 (Phase 4 Advanced, step 1) ------------------------------------------------

    @Test
    fun waitingRow_isShownAsWaiting_withoutResult() = runTest {
        dao.insert(waitingRow("Cycled to work", createdAt = 5, distance = 8.0))
        repository.add("Short shower", null, analysis, receivedAt = 1)

        val records = repository.observeAll().first()
        assertEquals(listOf("Cycled to work", "Short shower"), records.map { it.inputText })
        val waiting = records.first()
        assertEquals(RecordStatus.WAITING, waiting.status)
        assertNull(waiting.analysis)
        assertEquals(5L, waiting.time)
        assertEquals(8.0, waiting.distanceKm!!, 0.0)
    }

    @Test
    fun completeStatusWithoutResult_isNeverShownAsComplete() {
        val broken = waitingRow("x", createdAt = 1).copy(status = "COMPLETE")
        val record = broken.toDomain()
        assertEquals(RecordStatus.WAITING, record.status)
        assertNull(record.analysis)
    }

    @Test
    fun time_usesCompletedAt() {
        val row = newEntity("x", null, analysis, receivedAt = 10).copy(createdAt = 3, completedAt = 10)
        assertEquals(10L, row.toDomain().time)
    }

    @Test
    fun completeWaiting_onlyOnce_andNeverOverwritesComplete() = runTest {
        val waiting = dao.insert(waitingRow("Cycled to work", createdAt = 5))
        val complete = repository.add("Short shower", null, analysis, receivedAt = 1)

        assertEquals(1, dao.completeWaiting(waiting, "transport", true, 0.8, "Tip", 900, completedAt = 20, transportMode = null))
        assertEquals(0, dao.completeWaiting(waiting, "water", true, 9.9, "Other", 1, completedAt = 30, transportMode = null))
        assertEquals(0, dao.completeWaiting(complete, "water", true, 9.9, "Other", 1, completedAt = 30, transportMode = null))

        assertEquals(0.8, dao.getById(waiting)!!.co2SavedKg!!, 0.0)
        assertEquals(0.85, dao.getById(complete)!!.co2SavedKg!!, 0.0)
    }

    private fun waitingRow(text: String, createdAt: Long, distance: Double? = null) = HistoryEntity(
        createdAt = createdAt, inputText = text, distanceKm = distance, category = null, isEcoAction = null,
        co2SavedKg = null, tip = null, processingTimeMs = null, status = "WAITING", completedAt = null,
    )

    // --- addWaiting (Phase 4 Advanced, step 3) ---------------------------------------------

    @Test
    fun addWaiting_savesWaitingWithoutResult_andNoDuplicates() = runTest {
        val first = repository.addWaiting("Cycled to work", 8.0, savedAt = 7)
        val again = repository.addWaiting("Cycled to work", 8.0, savedAt = 9)
        val otherDistance = repository.addWaiting("Cycled to work", null, savedAt = 10)

        assertTrue(first is WaitingSave.Saved)
        assertEquals(WaitingSave.AlreadyWaiting((first as WaitingSave.Saved).id), again)
        assertTrue(otherDistance is WaitingSave.Saved)

        val row = dao.getById(first.id)!!
        assertEquals("WAITING", row.status)
        assertNull(row.category)
        assertNull(row.completedAt)
        assertEquals(7L, row.createdAt)
        assertEquals(2, repository.observeAll().first().count { it.status == RecordStatus.WAITING })
    }

    @Test
    fun completeWaiting_turnsWaitingIntoComplete_onlyOnce() = runTest {
        val id = (repository.addWaiting("Cycled to work", 8.0, savedAt = 7) as WaitingSave.Saved).id

        assertTrue(repository.completeWaiting(id, analysis, receivedAt = 50))
        assertFalse(repository.completeWaiting(id, analysis.copy(co2SavedKg = 9.9), receivedAt = 60))

        val record = repository.get(id)!!
        assertEquals(RecordStatus.COMPLETE, record.status)
        assertEquals(analysis, record.analysis)
        assertEquals(50L, record.time) // time = when the result was received
        assertEquals(id, repository.observeAll().first().first().id) // moved to the top
    }

    // --- transport mode (schema v3, progress feature) ---------------------------------------

    @Test
    fun transportMode_isStoredAndRead() = runTest {
        val bike = analysis.copy(transportMode = TransportMode.BICYCLE)
        val id = repository.add("Cycled to work", 12.0, bike, receivedAt = 1)

        assertEquals("bicycle", dao.getById(id)!!.transportMode)
        assertEquals(TransportMode.BICYCLE, repository.get(id)!!.analysis!!.transportMode)
    }

    @Test
    fun olderRecordsWithoutMode_readAsNull() {
        val row = newEntity("x", null, analysis, 1).copy(transportMode = null)
        assertNull(row.toDomain().analysis!!.transportMode)
        assertNull(newEntity("x", null, analysis, 1).copy(transportMode = "scooter").toDomain().analysis!!.transportMode)
    }

    @Test
    fun sendingWaiting_storesTransportMode() = runTest {
        val id = (repository.addWaiting("Walked to uni", 3.0, savedAt = 1) as WaitingSave.Saved).id
        repository.completeWaiting(id, analysis.copy(transportMode = TransportMode.WALKING), receivedAt = 5)
        assertEquals(TransportMode.WALKING, repository.get(id)!!.analysis!!.transportMode)
    }
}

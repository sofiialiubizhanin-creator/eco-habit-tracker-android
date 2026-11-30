package com.ecohabit.app.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Runs on the phone (instrumented test) against an in-memory database: nothing is stored on the device. */
@RunWith(AndroidJUnit4::class)
class HistoryDaoTest {

    private lateinit var db: EcoDatabase
    private lateinit var dao: HistoryDao

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), EcoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.historyDao()
    }

    @After
    fun tearDown() = db.close()

    private fun record(createdAt: Long, text: String = "Cycled to work", distance: Double? = null) = HistoryEntity(
        createdAt = createdAt,
        inputText = text,
        distanceKm = distance,
        category = "transport",
        isEcoAction = true,
        co2SavedKg = 0.5,
        tip = "Keep cycling!",
        processingTimeMs = 900,
        status = "COMPLETE",
        completedAt = createdAt,
    )

    @Test
    fun insertAndGet_returnsAllFields() = runBlocking {
        val id = dao.insert(record(1_000, distance = 2.5))
        val saved = dao.getById(id)
        assertEquals(record(1_000, distance = 2.5).copy(id = id), saved)
    }

    @Test
    fun observeAll_isNewestFirst() = runBlocking {
        dao.insert(record(1_000, "first"))
        dao.insert(record(3_000, "third"))
        dao.insert(record(2_000, "second"))
        assertEquals(listOf("third", "second", "first"), dao.observeAll().first().map { it.inputText })
    }

    @Test
    fun emptyHistory_isEmptyList() = runBlocking {
        assertEquals(emptyList<HistoryEntity>(), dao.observeAll().first())
    }

    @Test
    fun deleteById_removesOnlyThatRecord() = runBlocking {
        val keep = dao.insert(record(1_000, "keep"))
        val remove = dao.insert(record(2_000, "remove"))
        assertEquals(1, dao.deleteById(remove))
        assertNull(dao.getById(remove))
        assertEquals(listOf(keep), dao.observeAll().first().map { it.id })
        assertEquals(0, dao.deleteById(remove)) // already gone
    }

    @Test
    fun deleteAll_clearsHistory() = runBlocking {
        dao.insert(record(1_000))
        dao.insert(record(2_000))
        assertEquals(2, dao.deleteAll())
        assertEquals(emptyList<HistoryEntity>(), dao.observeAll().first())
    }
}

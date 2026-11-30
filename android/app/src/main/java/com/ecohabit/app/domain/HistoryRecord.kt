package com.ecohabit.app.domain

import kotlinx.coroutines.flow.Flow

/**
 * One saved analysis, as shown in the history. Historic: it keeps the result exactly as it was
 * received and is never re-analyzed or updated.
 */
data class HistoryRecord(
    val id: Long,
    /** Time the result was received, epoch milliseconds. */
    val receivedAt: Long,
    val inputText: String,
    val distanceKm: Double?,
    val analysis: EcoAnalysis,
    val status: RecordStatus,
)

enum class RecordStatus {
    /** A successful, complete result. The only status at the Basic level. */
    COMPLETE,
}

/** Local history storage. The UI uses only this interface, never the database directly. */
interface HistoryRepository {
    /** Saves a successful result and returns the new record's ID. */
    suspend fun add(inputText: String, distanceKm: Double?, analysis: EcoAnalysis, receivedAt: Long): Long

    /** All records, newest first; emits again after every change. */
    fun observeAll(): Flow<List<HistoryRecord>>

    suspend fun get(id: Long): HistoryRecord?

    /** Returns true if the record existed and was deleted. */
    suspend fun delete(id: Long): Boolean

    /** Deletes all records. */
    suspend fun clear()
}

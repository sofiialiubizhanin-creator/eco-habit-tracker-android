package com.ecohabit.app.domain

import kotlinx.coroutines.flow.Flow

/**
 * One saved request, as shown in the history.
 * COMPLETE: historic, keeps the result exactly as it was received, never re-analyzed or changed.
 * WAITING: saved without a backend connection; no result yet ([analysis] is null) until it is sent.
 */
data class HistoryRecord(
    val id: Long,
    /** COMPLETE: time the result was received. WAITING: time the request was saved. Epoch milliseconds. */
    val time: Long,
    val inputText: String,
    val distanceKm: Double?,
    val analysis: EcoAnalysis?,
    val status: RecordStatus,
)

/** Result of [HistoryRepository.addWaiting]. */
sealed interface WaitingSave {
    data class Saved(val id: Long) : WaitingSave
    data class AlreadyWaiting(val id: Long) : WaitingSave
}

enum class RecordStatus {
    /** A successful, complete result. */
    COMPLETE,

    /** Saved without a backend connection; waits to be sent manually (Phase 4, Advanced). */
    WAITING,
}

/** Local history storage. The UI uses only this interface, never the database directly. */
interface HistoryRepository {
    /** Saves a successful result and returns the new record's ID. */
    suspend fun add(inputText: String, distanceKm: Double?, analysis: EcoAnalysis, receivedAt: Long): Long

    /**
     * Saves a request that couldn't reach the backend, with status WAITING (no result).
     * If an identical waiting request (same text and distance) already exists, nothing new is saved.
     */
    suspend fun addWaiting(inputText: String, distanceKm: Double?, savedAt: Long): WaitingSave

    /**
     * Stores the result of a sent WAITING request: it becomes COMPLETE with [receivedAt] as its time.
     * Returns false if the record is gone or no longer WAITING (a completed record is never overwritten).
     */
    suspend fun completeWaiting(id: Long, analysis: EcoAnalysis, receivedAt: Long): Boolean

    /** All records, newest first; emits again after every change. */
    fun observeAll(): Flow<List<HistoryRecord>>

    suspend fun get(id: Long): HistoryRecord?

    /** Returns true if the record existed and was deleted. */
    suspend fun delete(id: Long): Boolean

    /** Deletes all records. */
    suspend fun clear()
}

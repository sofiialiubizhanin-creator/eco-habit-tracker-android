package com.ecohabit.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Database operations for the history. Used only by the repository, never by UI code. */
@Dao
interface HistoryDao {

    /** Adds a record and returns its new local ID. */
    @Insert
    suspend fun insert(record: HistoryEntity): Long

    /** All records, newest first (by the time the result was received, or the time a waiting request was saved). */
    @Query("SELECT * FROM history_records ORDER BY COALESCE(completed_at, created_at) DESC, id DESC")
    fun observeAll(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history_records WHERE id = :id")
    suspend fun getById(id: Long): HistoryEntity?

    /** A WAITING record with exactly this text and distance (null-safe comparison with IS), if any. */
    @Query(
        "SELECT * FROM history_records WHERE status = 'WAITING' AND input_text = :inputText " +
            "AND distance_km IS :distanceKm LIMIT 1",
    )
    suspend fun findWaiting(inputText: String, distanceKm: Double?): HistoryEntity?

    /**
     * Stores the result of a WAITING record. Only updates if it is still WAITING, so a completed record is
     * never overwritten, even if two sends ever finished. Returns the number of updated rows (0 or 1).
     */
    @Query(
        "UPDATE history_records SET status = 'COMPLETE', category = :category, is_eco_action = :isEcoAction, " +
            "co2_saved_kg = :co2SavedKg, tip = :tip, processing_time_ms = :processingTimeMs, " +
            "completed_at = :completedAt, transport_mode = :transportMode WHERE id = :id AND status = 'WAITING'",
    )
    suspend fun completeWaiting(
        id: Long,
        category: String,
        isEcoAction: Boolean,
        co2SavedKg: Double,
        tip: String,
        processingTimeMs: Long,
        completedAt: Long,
        transportMode: String?,
    ): Int

    /** Returns the number of deleted rows (0 if the record did not exist). */
    @Query("DELETE FROM history_records WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("DELETE FROM history_records")
    suspend fun deleteAll(): Int
}

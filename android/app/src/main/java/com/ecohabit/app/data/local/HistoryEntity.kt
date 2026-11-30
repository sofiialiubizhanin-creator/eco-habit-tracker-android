package com.ecohabit.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One saved request (docs/plans/phase4-history-plan.md, phase4-advanced-plan.md).
 * COMPLETE: a successful result; WAITING: a request saved without a backend connection (result columns are null).
 * No error texts, keys, addresses or device identifiers are stored.
 */
@Entity(tableName = "history_records", indices = [Index("created_at")])
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Time the record was created (request prepared, or result received), epoch milliseconds. */
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "input_text") val inputText: String,
    @ColumnInfo(name = "distance_km") val distanceKm: Double?,
    // Result: null while the record is WAITING.
    val category: String?,
    @ColumnInfo(name = "is_eco_action") val isEcoAction: Boolean?,
    @ColumnInfo(name = "co2_saved_kg") val co2SavedKg: Double?,
    val tip: String?,
    @ColumnInfo(name = "processing_time_ms") val processingTimeMs: Long?,
    /** "COMPLETE" or "WAITING". */
    val status: String,
    /** Time the result was received; null while WAITING. */
    @ColumnInfo(name = "completed_at") val completedAt: Long?,
    /** Schema v3: bicycle, walking, … for transport results; null otherwise, while WAITING, or for older records. */
    @ColumnInfo(name = "transport_mode") val transportMode: String? = null,
)

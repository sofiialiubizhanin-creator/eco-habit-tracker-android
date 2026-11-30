package com.ecohabit.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One saved analysis (docs/plans/phase4-history-plan.md, section 2).
 * Only successful results are stored. No error texts, keys, addresses or device identifiers.
 */
@Entity(tableName = "history_records", indices = [Index("created_at")])
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Time the result was received, epoch milliseconds. */
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "input_text") val inputText: String,
    @ColumnInfo(name = "distance_km") val distanceKm: Double?,
    val category: String,
    @ColumnInfo(name = "is_eco_action") val isEcoAction: Boolean,
    @ColumnInfo(name = "co2_saved_kg") val co2SavedKg: Double,
    val tip: String,
    @ColumnInfo(name = "processing_time_ms") val processingTimeMs: Long,
    /** "COMPLETE" at the Basic level ("WAITING" is reserved for the Advanced level). */
    val status: String,
)

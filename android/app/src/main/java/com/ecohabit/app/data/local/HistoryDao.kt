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

    /** All records, newest first. Emits again whenever the table changes. */
    @Query("SELECT * FROM history_records ORDER BY created_at DESC, id DESC")
    fun observeAll(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history_records WHERE id = :id")
    suspend fun getById(id: Long): HistoryEntity?

    /** Returns the number of deleted rows (0 if the record did not exist). */
    @Query("DELETE FROM history_records WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("DELETE FROM history_records")
    suspend fun deleteAll(): Int
}

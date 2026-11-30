package com.ecohabit.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Local database of the app, stored in its private storage (other apps can't read it).
 * exportSchema = false: no schema history files are kept (version 1, study project).
 */
@Database(entities = [HistoryEntity::class], version = 1, exportSchema = false)
abstract class EcoDatabase : RoomDatabase() {

    abstract fun historyDao(): HistoryDao

    companion object {
        private const val NAME = "ecohabit.db"

        fun create(context: Context): EcoDatabase =
            Room.databaseBuilder(context.applicationContext, EcoDatabase::class.java, NAME).build()
    }
}

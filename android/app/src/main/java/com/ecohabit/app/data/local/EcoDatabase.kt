package com.ecohabit.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Local database of the app, stored in its private storage (other apps can't read it).
 * exportSchema = false: no schema history files are kept (study project).
 *
 * Version 2 (Phase 4, Advanced): result columns nullable (WAITING records), new column completed_at.
 * Version 3 (Progress feature): new nullable column transport_mode.
 */
@Database(entities = [HistoryEntity::class], version = 3, exportSchema = false)
abstract class EcoDatabase : RoomDatabase() {

    abstract fun historyDao(): HistoryDao

    companion object {
        private const val NAME = "ecohabit.db"

        fun create(context: Context): EcoDatabase =
            Room.databaseBuilder(context.applicationContext, EcoDatabase::class.java, NAME)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()

        /**
         * 1 -> 2 keeps all existing records. SQLite can't make columns nullable, so the table is rebuilt:
         * create the new table, copy every row (completed_at = created_at, they are all COMPLETE), drop, rename.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_1_2_SQL.forEach(db::execSQL)
            }
        }

        /** 2 -> 3 keeps all records: adds a nullable column (existing rows get NULL). */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_2_3_SQL.forEach(db::execSQL)
            }
        }
    }
}

/** The SQL of migration 2 -> 3. */
internal val MIGRATION_2_3_SQL = listOf(
    "ALTER TABLE `history_records` ADD COLUMN `transport_mode` TEXT",
)

/** The SQL of migration 1 -> 2 (kept as plain strings so it can be reviewed and checked outside Android). */
internal val MIGRATION_1_2_SQL = listOf(
    "CREATE TABLE IF NOT EXISTS `history_records_new` (" +
        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `created_at` INTEGER NOT NULL, " +
        "`input_text` TEXT NOT NULL, `distance_km` REAL, `category` TEXT, `is_eco_action` INTEGER, " +
        "`co2_saved_kg` REAL, `tip` TEXT, `processing_time_ms` INTEGER, `status` TEXT NOT NULL, " +
        "`completed_at` INTEGER)",
    "INSERT INTO `history_records_new` (`id`, `created_at`, `input_text`, `distance_km`, `category`, " +
        "`is_eco_action`, `co2_saved_kg`, `tip`, `processing_time_ms`, `status`, `completed_at`) " +
        "SELECT `id`, `created_at`, `input_text`, `distance_km`, `category`, `is_eco_action`, `co2_saved_kg`, " +
        "`tip`, `processing_time_ms`, `status`, `created_at` FROM `history_records`",
    "DROP TABLE `history_records`",
    "ALTER TABLE `history_records_new` RENAME TO `history_records`",
    "CREATE INDEX IF NOT EXISTS `index_history_records_created_at` ON `history_records` (`created_at`)",
)

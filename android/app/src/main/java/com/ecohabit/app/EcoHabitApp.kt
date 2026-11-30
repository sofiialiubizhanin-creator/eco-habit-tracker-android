package com.ecohabit.app

import android.app.Application
import com.ecohabit.app.data.RoomHistoryRepository
import com.ecohabit.app.data.local.EcoDatabase
import com.ecohabit.app.domain.HistoryRepository

/** Application class: creates long-lived objects once (a simple manual dependency container). */
class EcoHabitApp : Application() {

    /** One database for the whole app, opened on first use. */
    val database: EcoDatabase by lazy { EcoDatabase.create(this) }

    /** Local history of successful analyses (Phase 4). */
    val historyRepository: HistoryRepository by lazy { RoomHistoryRepository(database.historyDao()) }
}

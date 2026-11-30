package com.ecohabit.app

import android.app.Application
import com.ecohabit.app.data.EcoRepository
import com.ecohabit.app.data.NetworkCoachRepository
import com.ecohabit.app.data.NetworkEcoRepository
import com.ecohabit.app.data.RoomHistoryRepository
import com.ecohabit.app.data.remote.EcoApi
import com.ecohabit.app.data.remote.createEcoApi
import com.ecohabit.app.data.local.EcoDatabase
import com.ecohabit.app.domain.CoachRepository
import com.ecohabit.app.domain.HistoryRepository

/** Application class: creates long-lived objects once (a simple manual dependency container). */
class EcoHabitApp : Application() {

    /** One database for the whole app, opened on first use. */
    val database: EcoDatabase by lazy { EcoDatabase.create(this) }

    /** One HTTP client for the backend (address from local.properties). */
    private val ecoApi: EcoApi by lazy { createEcoApi(BuildConfig.BACKEND_URL) }

    /** Calls the backend. Shared by the Analyze tab and by sending waiting requests from History. */
    val ecoRepository: EcoRepository by lazy { NetworkEcoRepository(ecoApi) }

    /** Weekly Eco Coach (Phase 6). */
    val coachRepository: CoachRepository by lazy { NetworkCoachRepository(ecoApi) }

    /** Local history of successful analyses and waiting requests (Phase 4). */
    val historyRepository: HistoryRepository by lazy { RoomHistoryRepository(database.historyDao()) }
}

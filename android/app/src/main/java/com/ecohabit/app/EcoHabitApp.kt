package com.ecohabit.app

import android.app.Application
import com.ecohabit.app.data.local.EcoDatabase

/** Application class: creates long-lived objects once (a simple manual dependency container). */
class EcoHabitApp : Application() {

    /** One database for the whole app, opened on first use. */
    val database: EcoDatabase by lazy { EcoDatabase.create(this) }
}

package com.ecohabit.app.domain

/** Result of the AI analysis, in the app's own model (independent of the JSON format). */
data class EcoAnalysis(
    val category: EcoCategory,
    val isEcoAction: Boolean,
    val co2SavedKg: Double,
    val tip: String,
    val processingTimeMs: Long,
    /** Only for TRANSPORT (bicycle, walking, …); null otherwise or when unknown. Used by the badges. */
    val transportMode: TransportMode? = null,
)

enum class TransportMode(val apiValue: String) {
    BICYCLE("bicycle"),
    WALKING("walking"),
    PUBLIC_TRANSPORT("public_transport"),
    CARPOOL("carpool"),
    OTHER("other");

    companion object {
        /** Unknown or missing -> null (optional metadata, never an invalid response). */
        fun fromApi(value: String?): TransportMode? = entries.firstOrNull { it.apiValue == value }
    }
}

enum class EcoCategory(val apiValue: String) {
    TRANSPORT("transport"),
    WASTE("waste"),
    WATER("water"),
    ENERGY("energy"),
    FOOD("food"),
    OTHER("other");

    companion object {
        /** Returns null for an unknown value, so the caller can treat it as an invalid response. */
        fun fromApi(value: String): EcoCategory? = entries.firstOrNull { it.apiValue == value }
    }
}

/** Input limits, the same as on the backend (docs/api-spec.md). */
object InputRules {
    const val MIN_LENGTH = 3
    const val MAX_LENGTH = 500

    /** Max distance in km, the same as the backend's DISTANCE_MAX_KM (tied to its 100 kg CO₂ cap). */
    const val MAX_DISTANCE_KM = 200
}

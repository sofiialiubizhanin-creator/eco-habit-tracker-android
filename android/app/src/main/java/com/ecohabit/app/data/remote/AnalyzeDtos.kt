package com.ecohabit.app.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// DTOs (data transfer objects): exact copies of the backend JSON (docs/api-spec.md).

@Serializable
data class AnalyzeRequestDto(
    val text: String,
    // Optional. Default values are not encoded (encodeDefaults = false), so null means "field omitted".
    @SerialName("distance_km") val distanceKm: Double? = null,
)

@Serializable
data class AnalyzeResponseDto(
    val category: String,
    @SerialName("is_eco_action") val isEcoAction: Boolean,
    @SerialName("co2_saved_kg") val co2SavedKg: Double,
    val tip: String,
    @SerialName("processing_time_ms") val processingTimeMs: Long,
    // Optional (added with the Progress feature); older backends don't send it.
    @SerialName("transport_mode") val transportMode: String? = null,
)

@Serializable
data class ErrorResponseDto(
    val error: ErrorBodyDto,
)

@Serializable
data class ErrorBodyDto(
    val code: String,
    val message: String,
    val details: List<ErrorDetailDto>? = null,
)

@Serializable
data class ErrorDetailDto(
    val field: String,
    val issue: String,
)

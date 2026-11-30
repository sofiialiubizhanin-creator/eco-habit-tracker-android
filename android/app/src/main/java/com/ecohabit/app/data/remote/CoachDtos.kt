package com.ecohabit.app.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// DTOs of POST /api/v1/coach (docs/api-spec.md, section 6). Only aggregated numbers are sent.

@Serializable
data class CoachRequestDto(
    val goals: List<CoachGoalDto>,
    val language: String,
)

@Serializable
data class CoachGoalDto(
    val goal: String,
    val current: Double,
    val target: Double,
)

@Serializable
data class CoachResponseDto(
    val suggestions: List<CoachSuggestionDto>,
    val summary: String,
    @SerialName("all_goals_done") val allGoalsDone: Boolean,
    val source: String,
    @SerialName("processing_time_ms") val processingTimeMs: Long,
)

@Serializable
data class CoachSuggestionDto(
    val goal: String,
    val title: String,
    val action: String,
    @SerialName("estimated_co2_kg") val estimatedCo2Kg: Double,
)

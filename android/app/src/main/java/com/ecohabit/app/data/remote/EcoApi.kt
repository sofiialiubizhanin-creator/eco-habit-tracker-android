package com.ecohabit.app.data.remote

import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import java.util.concurrent.TimeUnit

/** HTTP API of the backend. Retrofit generates the implementation. */
interface EcoApi {
    @POST("api/v1/analyze")
    suspend fun analyze(@Body request: AnalyzeRequestDto): AnalyzeResponseDto

    /** Weekly Eco Coach (Phase 6). */
    @POST("api/v1/coach")
    suspend fun coach(@Body request: CoachRequestDto): CoachResponseDto
}

/** JSON settings: unknown extra fields from the server are ignored (forward compatible). */
val ecoJson: Json = Json {
    ignoreUnknownKeys = true
}

/**
 * Creates the API client.
 * Read timeout 30 s is longer than the backend's AI timeout (20 s), so the backend's own 504 arrives first.
 */
fun createEcoApi(
    baseUrl: String,
    connectTimeoutSeconds: Long = 10,
    readTimeoutSeconds: Long = 30,
): EcoApi {
    val httpClient = OkHttpClient.Builder()
        .connectTimeout(connectTimeoutSeconds, TimeUnit.SECONDS)
        .readTimeout(readTimeoutSeconds, TimeUnit.SECONDS)
        .writeTimeout(readTimeoutSeconds, TimeUnit.SECONDS)
        .build()

    return Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(httpClient)
        .addConverterFactory(ecoJson.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(EcoApi::class.java)
}

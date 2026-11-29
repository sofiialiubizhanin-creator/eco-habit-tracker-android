package com.ecohabit.app.data

import com.ecohabit.app.data.remote.AnalyzeRequestDto
import com.ecohabit.app.data.remote.AnalyzeResponseDto
import com.ecohabit.app.data.remote.EcoApi
import com.ecohabit.app.data.remote.ErrorResponseDto
import com.ecohabit.app.data.remote.ecoJson
import com.ecohabit.app.domain.AnalysisError
import com.ecohabit.app.domain.AnalysisOutcome
import com.ecohabit.app.domain.EcoAnalysis
import com.ecohabit.app.domain.EcoCategory
import com.ecohabit.app.domain.InputRules
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import kotlin.coroutines.cancellation.CancellationException

interface EcoRepository {
    /** Validates the text, calls the backend and never throws: every problem becomes [AnalysisOutcome.Failure]. */
    suspend fun analyze(text: String): AnalysisOutcome
}

class NetworkEcoRepository(private val api: EcoApi) : EcoRepository {

    override suspend fun analyze(text: String): AnalysisOutcome {
        val trimmed = text.trim()
        validate(trimmed)?.let { return AnalysisOutcome.Failure(it) }

        return try {
            val dto = api.analyze(AnalyzeRequestDto(trimmed))
            dto.toDomain()
                ?.let { AnalysisOutcome.Success(it) }
                ?: AnalysisOutcome.Failure(AnalysisError.InvalidResponse)
        } catch (e: CancellationException) {
            throw e // the screen was closed: stop quietly, this is not an error
        } catch (e: Exception) {
            AnalysisOutcome.Failure(e.toAnalysisError())
        }
    }

    private fun validate(text: String): AnalysisError? = when {
        text.length < InputRules.MIN_LENGTH -> AnalysisError.EmptyInput
        text.length > InputRules.MAX_LENGTH -> AnalysisError.TooLong
        else -> null
    }
}

/** DTO -> domain model. Returns null if the data breaks the contract (e.g. unknown category). */
internal fun AnalyzeResponseDto.toDomain(): EcoAnalysis? {
    val category = EcoCategory.fromApi(category) ?: return null
    if (co2SavedKg.isNaN() || co2SavedKg < 0) return null
    return EcoAnalysis(
        category = category,
        isEcoAction = isEcoAction,
        co2SavedKg = co2SavedKg,
        tip = tip,
        processingTimeMs = processingTimeMs,
    )
}

/** Exception -> app error. The order matters: a timeout is also an IOException. */
internal fun Exception.toAnalysisError(): AnalysisError = when {
    this is HttpException -> toServerError()
    // Timeout while CONNECTING: the server is not reachable (e.g. it is off and Windows Firewall
    // silently drops the connection). OkHttp's message: "failed to connect to ..." / "connect timed out".
    this is SocketTimeoutException && isConnectTimeout() -> AnalysisError.NoConnection
    // Timeout while WAITING FOR THE ANSWER: the server is reachable but too slow.
    this is InterruptedIOException -> AnalysisError.Timeout // includes other SocketTimeoutExceptions
    this is IOException -> AnalysisError.NoConnection // no route, connection refused, unknown host
    this is SerializationException || this is IllegalArgumentException -> AnalysisError.InvalidResponse
    else -> AnalysisError.Unknown
}

private fun SocketTimeoutException.isConnectTimeout(): Boolean =
    message?.contains("connect", ignoreCase = true) == true

private fun HttpException.toServerError(): AnalysisError.Server {
    val body = try {
        response()?.errorBody()?.string()
    } catch (e: IOException) {
        null
    }
    val parsed = body?.let {
        try {
            ecoJson.decodeFromString(ErrorResponseDto.serializer(), it)
        } catch (e: SerializationException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }
    return AnalysisError.Server(
        httpStatus = code(),
        code = parsed?.error?.code,
        message = parsed?.error?.message,
    )
}

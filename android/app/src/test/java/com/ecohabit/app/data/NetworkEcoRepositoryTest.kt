package com.ecohabit.app.data

import com.ecohabit.app.data.remote.createEcoApi
import com.ecohabit.app.domain.AnalysisError
import com.ecohabit.app.domain.AnalysisOutcome
import com.ecohabit.app.domain.EcoCategory
import com.ecohabit.app.domain.TransportMode
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Repository tests against a fake HTTP server (MockWebServer). No real backend needed. */
class NetworkEcoRepositoryTest {

    private lateinit var server: MockWebServer
    private lateinit var repository: NetworkEcoRepository

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val api = createEcoApi(server.url("/").toString(), connectTimeoutSeconds = 1, readTimeoutSeconds = 1)
        repository = NetworkEcoRepository(api)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun json(code: Int, body: String) =
        MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    private fun failure(outcome: AnalysisOutcome): AnalysisError {
        assertTrue("Expected Failure but got $outcome", outcome is AnalysisOutcome.Failure)
        return (outcome as AnalysisOutcome.Failure).error
    }

    // --- correct data --------------------------------------------------------------------

    @Test
    fun success_mapsJsonToDomainModel_andSendsTrimmedText() = runTest {
        server.enqueue(
            json(
                200,
                """{"category":"transport","is_eco_action":true,"co2_saved_kg":0.85,
                   "tip":"Keep cycling!","processing_time_ms":1240,"new_field":"ignored"}""",
            ),
        )

        val outcome = repository.analyze("  Cycled to work  ")

        assertTrue(outcome is AnalysisOutcome.Success)
        val analysis = (outcome as AnalysisOutcome.Success).analysis
        assertEquals(EcoCategory.TRANSPORT, analysis.category)
        assertEquals(true, analysis.isEcoAction)
        assertEquals(0.85, analysis.co2SavedKg, 0.0001)
        assertEquals("Keep cycling!", analysis.tip)
        assertEquals(1240L, analysis.processingTimeMs)

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/v1/analyze", request.path)
        assertEquals("""{"text":"Cycled to work"}""", request.body.readUtf8())
    }

    // --- empty / too long input: no request is sent -------------------------------------------

    @Test
    fun emptyInput_isRejectedWithoutRequest() = runTest {
        assertEquals(AnalysisError.EmptyInput, failure(repository.analyze("   ")))
        assertEquals(AnalysisError.EmptyInput, failure(repository.analyze("ab")))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun tooLongInput_isRejectedWithoutRequest() = runTest {
        assertEquals(AnalysisError.TooLong, failure(repository.analyze("a".repeat(501))))
        assertEquals(0, server.requestCount)
    }

    // --- server errors ----------------------------------------------------------------

    @Test
    fun serverError_readsCodeAndMessage() = runTest {
        server.enqueue(
            json(
                503,
                """{"error":{"code":"AI_BUSY","message":"AI service is busy right now.","details":null}}""",
            ),
        )

        val error = failure(repository.analyze("Cycled to work"))

        assertEquals(AnalysisError.Server(503, "AI_BUSY", "AI service is busy right now."), error)
    }

    @Test
    fun serverError_withNonJsonBody_stillGivesServerError() = runTest {
        server.enqueue(MockResponse().setResponseCode(502).setBody("<html>Bad Gateway</html>"))

        val error = failure(repository.analyze("Cycled to work"))

        assertEquals(AnalysisError.Server(502, null, null), error)
    }

    // --- invalid JSON / structure ---------------------------------------------------------------

    @Test
    fun invalidJson_givesInvalidResponse() = runTest {
        server.enqueue(json(200, """{"category": "transport", """))
        assertEquals(AnalysisError.InvalidResponse, failure(repository.analyze("Cycled to work")))
    }

    @Test
    fun missingField_givesInvalidResponse() = runTest {
        server.enqueue(json(200, """{"category":"transport","is_eco_action":true}"""))
        assertEquals(AnalysisError.InvalidResponse, failure(repository.analyze("Cycled to work")))
    }

    @Test
    fun wrongType_givesInvalidResponse() = runTest {
        server.enqueue(
            json(
                200,
                """{"category":"transport","is_eco_action":true,"co2_saved_kg":"a lot",
                   "tip":"x","processing_time_ms":1}""",
            ),
        )
        assertEquals(AnalysisError.InvalidResponse, failure(repository.analyze("Cycled to work")))
    }

    @Test
    fun unknownCategory_givesInvalidResponse() = runTest {
        server.enqueue(
            json(
                200,
                """{"category":"space","is_eco_action":true,"co2_saved_kg":1.0,
                   "tip":"x","processing_time_ms":1}""",
            ),
        )
        assertEquals(AnalysisError.InvalidResponse, failure(repository.analyze("Cycled to work")))
    }

    // --- network problems --------------------------------------------------------------------

    @Test
    fun noAnswer_givesTimeout() = runTest {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        assertEquals(AnalysisError.Timeout, failure(repository.analyze("Cycled to work")))
    }

    @Test
    fun serverDown_givesNoConnection() = runTest {
        server.shutdown()
        assertEquals(AnalysisError.NoConnection, failure(repository.analyze("Cycled to work")))
    }

    // --- repeated request ---------------------------------------------------------------------

    @Test
    fun repeatedRequest_afterError_returnsNewResult() = runTest {
        server.enqueue(json(504, """{"error":{"code":"AI_TIMEOUT","message":"Timeout.","details":null}}"""))
        server.enqueue(
            json(
                200,
                """{"category":"water","is_eco_action":true,"co2_saved_kg":0.05,
                   "tip":"Nice","processing_time_ms":5}""",
            ),
        )

        assertTrue(repository.analyze("Short shower") is AnalysisOutcome.Failure)
        val second = repository.analyze("Short shower")
        assertEquals(EcoCategory.WATER, (second as AnalysisOutcome.Success).analysis.category)
    }
    // --- optional distance (Plan B step 5) ----------------------------------------------

    private val okBody =
        """{"category":"transport","is_eco_action":true,"co2_saved_kg":0.3,"tip":"x","processing_time_ms":1}"""

    @Test
    fun distance_isSentAsNumber_commaAccepted() = runTest {
        server.enqueue(json(200, okBody))
        assertTrue(repository.analyze("Walked to uni", "2,5") is AnalysisOutcome.Success)
        assertEquals("""{"text":"Walked to uni","distance_km":2.5}""", server.takeRequest().body.readUtf8())
    }

    @Test
    fun blankDistance_isOmitted() = runTest {
        server.enqueue(json(200, okBody))
        repository.analyze("Walked to uni", "   ")
        assertEquals("""{"text":"Walked to uni"}""", server.takeRequest().body.readUtf8())
    }

    @Test
    fun invalidDistance_isRejectedWithoutRequest() = runTest {
        for (bad in listOf("abc", "0", "-3", "201", "NaN", "Infinity", "1e9", "2.5.1")) {
            assertEquals("for '$bad'", AnalysisError.InvalidDistance, failure(repository.analyze("Walked to uni", bad)))
        }
        assertEquals(0, server.requestCount)
    }

    @Test
    fun textErrorWins_overDistanceError() = runTest {
        assertEquals(AnalysisError.EmptyInput, failure(repository.analyze("ab", "abc")))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun maxDistance_isAccepted() = runTest {
        server.enqueue(json(200, okBody))
        assertTrue(repository.analyze("Walked to uni", "200") is AnalysisOutcome.Success)
        assertEquals("""{"text":"Walked to uni","distance_km":200.0}""", server.takeRequest().body.readUtf8())
    }

    // --- transport mode (progress feature) --------------------------------------------------

    private suspend fun modeFor(json: String): TransportMode? {
        server.enqueue(json(200, json))
        return (repository.analyze("Cycled to work") as AnalysisOutcome.Success).analysis.transportMode
    }

    @Test
    fun transportMode_isMapped_unknownOrMissingIsNull() = runTest {
        val base = """"category":"transport","is_eco_action":true,"co2_saved_kg":1.0,"tip":"x","processing_time_ms":1"""
        assertEquals(TransportMode.BICYCLE, modeFor("{$base,\"transport_mode\":\"bicycle\"}"))
        assertEquals(null, modeFor("{$base,\"transport_mode\":null}"))
        assertEquals(null, modeFor("{$base,\"transport_mode\":\"scooter\"}")) // unknown -> null, still Success
        assertEquals(null, modeFor("{$base}")) // older backend without the field
    }
}

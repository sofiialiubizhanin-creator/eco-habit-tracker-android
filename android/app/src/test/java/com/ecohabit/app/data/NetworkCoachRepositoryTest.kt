package com.ecohabit.app.data

import com.ecohabit.app.data.remote.createEcoApi
import com.ecohabit.app.domain.AnalysisError
import com.ecohabit.app.domain.CoachOutcome
import com.ecohabit.app.domain.progress.ChecklistGoal
import com.ecohabit.app.domain.progress.ChecklistItem
import com.ecohabit.app.domain.progress.GoalProgress
import com.ecohabit.app.domain.progress.WeeklyChecklist
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Weekly Eco Coach over HTTP, against MockWebServer (no backend needed). */
class NetworkCoachRepositoryTest {

    private lateinit var server: MockWebServer
    private lateinit var repository: NetworkCoachRepository

    private val checklist = WeeklyChecklist(
        weekStart = 0, weekEnd = 1,
        items = listOf(
            ChecklistItem(ChecklistGoal.CYCLE_OR_WALK, GoalProgress(12.5, 20.0)),
            ChecklistItem(ChecklistGoal.PLANT_MEALS, GoalProgress(1.0, 3.0)),
            ChecklistItem(ChecklistGoal.RECYCLE, GoalProgress(2.0, 2.0)),
            ChecklistItem(ChecklistGoal.SAVE_WATER, GoalProgress(0.0, 3.0)),
            ChecklistItem(ChecklistGoal.SAVE_CO2, GoalProgress(3.4, 5.0)),
        ),
    )

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        repository = NetworkCoachRepository(createEcoApi(server.url("/").toString(), 1, 1))
    }

    @After
    fun tearDown() = server.shutdown()

    private fun json(code: Int, body: String) =
        MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    private val okBody = """{"suggestions":[
        {"goal":"save_water","title":"Showers","action":"Three short showers","estimated_co2_kg":0.9},
        {"goal":"teleport","title":"?","action":"?","estimated_co2_kg":1.0}],
        "summary":"Go!","all_goals_done":false,"source":"ai","processing_time_ms":1200,"extra":"ignored"}"""

    @Test
    fun sendsOnlyGoalNumbersAndLanguage_andMapsThePlan() = runTest {
        server.enqueue(json(200, okBody))

        val outcome = repository.plan(checklist, "uk")

        val request = server.takeRequest()
        assertEquals("/api/v1/coach", request.path)
        val body = Json.parseToJsonElement(request.body.readUtf8()).jsonObject
        assertEquals(setOf("goals", "language"), body.keys)
        assertEquals("uk", body["language"]!!.jsonPrimitive.content)
        val goals = body["goals"]!!.jsonArray.map { it.jsonObject }
        assertEquals(listOf("cycle_or_walk_km", "plant_meals", "recycle", "save_water", "save_co2_kg"),
            goals.map { it["goal"]!!.jsonPrimitive.content })
        assertEquals("12.5", goals[0]["current"]!!.jsonPrimitive.content)

        val plan = (outcome as CoachOutcome.Success).plan
        assertEquals(listOf(ChecklistGoal.SAVE_WATER), plan.suggestions.map { it.goal }) // unknown goal skipped
        assertEquals("Go!", plan.summary)
        assertFalse(plan.isFallback)
    }

    @Test
    fun otherLanguages_areSentAsEnglish() = runTest {
        server.enqueue(json(200, okBody))
        repository.plan(checklist, "de")
        assertTrue(server.takeRequest().body.readUtf8().contains("\"language\":\"en\""))
    }

    @Test
    fun allDone_andFallback_areMapped() = runTest {
        server.enqueue(json(200, """{"suggestions":[],"summary":"All done","all_goals_done":true,"source":"rules","processing_time_ms":0}"""))
        val done = (repository.plan(checklist, "en") as CoachOutcome.Success).plan
        assertTrue(done.allGoalsDone && done.suggestions.isEmpty())

        server.enqueue(json(200, okBody.replace("\"source\":\"ai\"", "\"source\":\"fallback\"")))
        assertTrue((repository.plan(checklist, "en") as CoachOutcome.Success).plan.isFallback)
    }

    @Test
    fun errors_useTheSameCategories() = runTest {
        server.enqueue(json(503, """{"error":{"code":"AI_BUSY","message":"AI service is busy right now.","details":null}}"""))
        assertEquals(CoachOutcome.Failure(AnalysisError.Server(503, "AI_BUSY", "AI service is busy right now.")),
            repository.plan(checklist, "en"))

        server.enqueue(json(200, "{ broken"))
        assertEquals(CoachOutcome.Failure(AnalysisError.InvalidResponse), repository.plan(checklist, "en"))

        server.enqueue(json(200, """{"suggestions":[],"summary":"x","all_goals_done":false,"source":"ai","processing_time_ms":1}"""))
        assertEquals(CoachOutcome.Failure(AnalysisError.InvalidResponse), repository.plan(checklist, "en")) // no usable plan

        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        assertEquals(CoachOutcome.Failure(AnalysisError.Timeout), repository.plan(checklist, "en"))

        server.shutdown()
        assertEquals(CoachOutcome.Failure(AnalysisError.NoConnection), repository.plan(checklist, "en"))
    }
}

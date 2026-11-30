"""Contract tests: the HTTP behaviour of the scenario "Analyze an eco action", fixed BEFORE the Phase 5 refactoring.

Rules: only HTTP requests and JSON responses are checked; no imports from `app`. All wiring goes through
tests/contract_client.py. This file was not edited during the refactoring (Phase 5, steps 2–5), which proves the
API didn't change. Step 6 (fallback extension) changed the contract on purpose: the response gained the field
`source` ("ai" or "fallback"); see the fallback tests at the end. The badges feature added `transport_mode`
on purpose (see the transport-mode tests at the end).
"""

import pytest

from tests.contract_client import make_contract_client, reset

URL = "/api/v1/analyze"
RESULT_KEYS = {"category", "is_eco_action", "co2_saved_kg", "tip", "processing_time_ms", "source", "transport_mode"}


@pytest.fixture(autouse=True)
def _cleanup():
    yield
    reset()


def assert_error(response, status, code, message):
    assert response.status_code == status
    body = response.json()
    assert set(body) == {"error"}
    assert body["error"]["code"] == code
    assert body["error"]["message"] == message
    return body["error"]


# --- service endpoints --------------------------------------------------------------------------

def test_health():
    response = make_contract_client(ai_mode="fake").get("/health")
    assert response.status_code == 200
    assert response.json() == {"status": "ok", "version": "0.1.0", "ai_configured": True}


def test_health_without_key():
    assert make_contract_client(ai_mode="gemini").get("/health").json()["ai_configured"] is False


# --- success ----------------------------------------------------------------------------------

def test_success_fake_mode():
    response = make_contract_client(ai_mode="fake").post(URL, json={"text": "  Cycled 5 km instead of the bus  "})
    assert response.status_code == 200
    body = response.json()
    assert set(body) == RESULT_KEYS
    assert body["category"] == "transport"
    assert body["is_eco_action"] is True
    assert body["co2_saved_kg"] == 0.5
    assert body["tip"] == "[test mode] Nice transport action! Try to repeat it this week."
    assert isinstance(body["processing_time_ms"], int)
    assert body["source"] == "ai"


def test_success_fake_mode_with_distance():
    body = make_contract_client(ai_mode="fake").post(
        URL, json={"text": "Walked to university", "distance_km": 10}
    ).json()
    assert body["co2_saved_kg"] == 1.5


def test_not_eco_action():
    body = make_contract_client(ai_mode="fake").post(URL, json={"text": "Watched a movie"}).json()
    assert (body["category"], body["is_eco_action"], body["co2_saved_kg"]) == ("other", False, 0.0)


def test_distance_field_overrides_ai_distance():
    body = make_contract_client("used_other_distance").post(
        URL, json={"text": "Cycled 65 km instead of driving", "distance_km": 20}
    ).json()
    assert body["co2_saved_kg"] == 3.08


# --- request errors ----------------------------------------------------------------------------

def test_empty_text():
    error = assert_error(
        make_contract_client(ai_mode="fake").post(URL, json={"text": "   "}),
        422, "VALIDATION_ERROR", "Text must be between 3 and 500 characters.",
    )
    assert error["details"] == [{"field": "text", "issue": "too_short"}]


def test_missing_text():
    error = assert_error(
        make_contract_client(ai_mode="fake").post(URL, json={}),
        422, "VALIDATION_ERROR", "Field 'text' is required.",
    )
    assert error["details"] == [{"field": "text", "issue": "missing"}]


@pytest.mark.parametrize("distance, issue", [(0, "too_small"), (250, "too_large"), ("5", "invalid_type")])
def test_invalid_distance(distance, issue):
    error = assert_error(
        make_contract_client(ai_mode="fake").post(URL, json={"text": "Walked to uni", "distance_km": distance}),
        422, "VALIDATION_ERROR", "Distance must be a number greater than 0 and at most 200 km.",
    )
    assert error["details"] == [{"field": "distance_km", "issue": issue}]


def test_unknown_field():
    error = assert_error(
        make_contract_client(ai_mode="fake").post(URL, json={"text": "Cycled", "name": "Anna"}),
        422, "VALIDATION_ERROR", "Request contains unknown fields. Only 'text' and 'distance_km' are allowed.",
    )
    assert error["details"] == [{"field": "name", "issue": "unknown_field"}]


def test_invalid_json():
    response = make_contract_client(ai_mode="fake").post(
        URL, content=b'{"text": "broken', headers={"Content-Type": "application/json"}
    )
    error = assert_error(response, 400, "INVALID_JSON", "Request body is not valid JSON.")
    assert error["details"] is None


def test_not_found_and_wrong_method():
    client = make_contract_client(ai_mode="fake")
    assert_error(client.get("/nothing"), 404, "NOT_FOUND", "Endpoint not found.")
    assert_error(client.get(URL), 405, "METHOD_NOT_ALLOWED", "HTTP method not allowed for this endpoint.")


# --- AI errors (controlled, no internal details) ---------------------------------------------------

@pytest.mark.parametrize(
    "provider, status, code, message",
    [
        ("timeout", 504, "AI_TIMEOUT", "AI service did not respond in time. Please try again."),
        ("busy", 503, "AI_BUSY", "AI service is busy right now. Please try again in a minute."),
        ("rate_limited", 503, "AI_RATE_LIMITED", "AI service limit reached. Please try again later."),
        ("service_error", 502, "AI_ERROR", "AI service is temporarily unavailable. Please try again."),
        ("bad_answer", 502, "AI_BAD_RESPONSE", "AI service returned an unexpected answer. Please try again."),
        ("crash", 500, "INTERNAL_ERROR", "Internal server error. Please try again later."),
    ],
)
def test_ai_errors(provider, status, code, message):
    response = make_contract_client(provider).post(URL, json={"text": "Cycled to work"})
    assert_error(response, status, code, message)
    assert "stub" not in response.text and "secret" not in response.text


def test_not_configured():
    assert_error(
        make_contract_client(ai_mode="gemini").post(URL, json={"text": "Cycled to work"}),
        503, "AI_NOT_CONFIGURED", "AI service is not configured on the server.",
    )


# --- test scenarios (used by the mandatory checks) -----------------------------------------------------

def test_scenario_ai_error():
    assert_error(
        make_contract_client(ai_mode="fake", test_scenario="ai_error").post(URL, json={"text": "Cycled to work"}),
        502, "AI_ERROR", "AI service is temporarily unavailable. Please try again.",
    )


def test_scenario_invalid_json():
    response = make_contract_client(ai_mode="fake", test_scenario="invalid_json").post(
        URL, json={"text": "Cycled to work"}
    )
    assert response.status_code == 200
    with pytest.raises(ValueError):
        response.json()


# --- Phase 5 extension: fallback provider -------------------------------------------------------------

FALLBACK_TIP = "Rough estimate (AI unavailable): a simple rule-based guess. Try again later for an AI analysis."


def test_fallback_on_ai_error():
    response = make_contract_client(ai_fallback_enabled=True, test_scenario="ai_error").post(
        URL, json={"text": "Walked to university", "distance_km": 10}
    )
    assert response.status_code == 200
    body = response.json()
    assert (body["source"], body["category"], body["co2_saved_kg"], body["tip"]) == (
        "fallback", "transport", 1.5, FALLBACK_TIP,
    )
    assert "internal-host" not in response.text


def test_fallback_when_ai_not_configured():
    body = make_contract_client(ai_mode="gemini", ai_fallback_enabled=True).post(
        URL, json={"text": "Took a short shower"}
    ).json()
    assert (body["source"], body["category"]) == ("fallback", "water")


def test_fallback_off_keeps_controlled_error():
    assert_error(
        make_contract_client(ai_mode="fake", test_scenario="ai_error").post(URL, json={"text": "Cycled to work"}),
        502, "AI_ERROR", "AI service is temporarily unavailable. Please try again.",
    )


# --- transport mode (badges feature) -------------------------------------------------------------------

@pytest.mark.parametrize(
    "text, mode",
    [
        ("Cycled 5 km instead of the bus", "bicycle"),
        ("Walked to university", "walking"),
        ("Took the bus instead of the car", "public_transport"),
        ("Sorted plastic for recycling", None),  # not transport -> null
    ],
)
def test_transport_mode(text, mode):
    body = make_contract_client(ai_mode="fake").post(URL, json={"text": text}).json()
    assert body["transport_mode"] == mode


# --- Phase 6: Weekly Eco Coach, POST /api/v1/coach (new endpoint) -------------------------------------

COACH_URL = "/api/v1/coach"
COACH_KEYS = {"suggestions", "summary", "all_goals_done", "source", "processing_time_ms"}
GOALS_MESSAGE = "Goals must contain each of the 5 weekly goals once, with 0 ≤ current ≤ 10000 and 0 < target ≤ 1000."


def week(cycle=12.5, meals=1, recycle=2, water=0, co2=3.4, **extra):
    goals = [
        {"goal": "cycle_or_walk_km", "current": cycle, "target": 20},
        {"goal": "plant_meals", "current": meals, "target": 3},
        {"goal": "recycle", "current": recycle, "target": 2},
        {"goal": "save_water", "current": water, "target": 3},
        {"goal": "save_co2_kg", "current": co2, "target": 5},
    ]
    return {"goals": goals, **extra}


def test_coach_success_fake_mode():
    response = make_contract_client(ai_mode="fake").post(COACH_URL, json=week(language="en"))
    assert response.status_code == 200
    body = response.json()
    assert set(body) == COACH_KEYS
    assert [s["goal"] for s in body["suggestions"]] == ["save_water", "plant_meals", "cycle_or_walk_km"]
    assert set(body["suggestions"][0]) == {"goal", "title", "action", "estimated_co2_kg"}
    assert (body["all_goals_done"], body["source"]) == (False, "ai")


def test_coach_all_done_no_suggestions():
    body = make_contract_client(ai_mode="gemini").post(COACH_URL, json=week(20, 3, 2, 3, 5)).json()
    # no key configured, but no AI call is needed
    assert (body["suggestions"], body["all_goals_done"], body["source"]) == ([], True, "rules")


@pytest.mark.parametrize(
    "payload, field, issue, message",
    [
        ({"goals": week()["goals"][:4]}, "goals", "wrong_count", GOALS_MESSAGE),
        ({"goals": week()["goals"][:4] + [week()["goals"][0]]}, "goals", "invalid_value", GOALS_MESSAGE),
        (week(cycle=-1), "goals.0.current", "too_small", GOALS_MESSAGE),
        (week(cycle="5"), "goals.0.current", "invalid_type", GOALS_MESSAGE),
        (week(language="de"), "language", "invalid_value", "Language must be 'en' or 'uk'."),
        (week(user="x"), "user", "unknown_field",
         "Request contains unknown fields. Only 'goals' and 'language' are allowed."),
    ],
)
def test_coach_validation_errors(payload, field, issue, message):
    error = assert_error(
        make_contract_client(ai_mode="fake").post(COACH_URL, json=payload), 422, "VALIDATION_ERROR", message
    )
    assert {"field": field, "issue": issue} in error["details"]


def test_coach_ai_errors_are_controlled():
    client = make_contract_client(coach="timeout")
    assert_error(client.post(COACH_URL, json=week()), 504, "AI_TIMEOUT",
                 "AI service did not respond in time. Please try again.")
    assert_error(make_contract_client(coach="only_done_goals").post(COACH_URL, json=week()), 502, "AI_BAD_RESPONSE",
                 "AI service returned an unexpected answer. Please try again.")
    assert_error(make_contract_client(ai_mode="gemini").post(COACH_URL, json=week()), 503, "AI_NOT_CONFIGURED",
                 "AI service is not configured on the server.")


def test_coach_fallback():
    body = make_contract_client(ai_fallback_enabled=True, test_scenario="ai_error").post(COACH_URL, json=week()).json()
    assert body["source"] == "fallback" and body["suggestions"]
    assert body["summary"].startswith("Rough plan (AI unavailable)")


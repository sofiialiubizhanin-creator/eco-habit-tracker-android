import pytest

from app.domain.errors import (
    AIBadResponseError,
    AIServiceError,
    AITimeoutError,
)
from app.domain.models import ProviderResult

URL = "/api/v1/analyze"


class StubAI:
    """AI replacement that returns a given result or raises a given error."""

    def __init__(self, result: ProviderResult | None = None, error: Exception | None = None):
        self.result = result
        self.error = error

    def analyze(self, text: str, distance_km: float | None = None) -> ProviderResult:
        if self.error:
            raise self.error
        return self.result


def assert_error(response, status: int, code: str):
    assert response.status_code == status
    body = response.json()
    assert set(body) == {"error"}
    assert body["error"]["code"] == code
    assert isinstance(body["error"]["message"], str) and body["error"]["message"]
    return body["error"]


# --- correct data ---------------------------------------------------------

def test_analyze_success_fake_mode(make_client):
    response = make_client(ai_mode="fake").post(URL, json={"text": "Cycled 5 km instead of taking the bus"})
    assert response.status_code == 200
    body = response.json()
    assert set(body) == {"category", "is_eco_action", "co2_saved_kg", "tip", "processing_time_ms", "source", "transport_mode"}
    assert body["category"] == "transport"
    assert body["is_eco_action"] is True
    assert body["co2_saved_kg"] == 0.5
    assert body["processing_time_ms"] >= 0


def test_text_is_trimmed_before_ai(make_client):
    seen = []

    class RecordingAI(StubAI):
        def analyze(self, text, distance_km=None):
            seen.append(text)
            return ProviderResult("water", True, 0.05, "Tip")

    make_client(ai_client=RecordingAI(), ai_mode="fake").post(URL, json={"text": "   short shower   "})
    assert seen == ["short shower"]


def test_not_eco_action_gets_zero_co2(make_client):
    ai = StubAI(ProviderResult("other", False, 3.0, "Try cycling."))
    body = make_client(ai_client=ai).post(URL, json={"text": "Watched a movie"}).json()
    assert body["is_eco_action"] is False
    assert body["co2_saved_kg"] == 0.0


def test_category_is_normalized_and_co2_rounded(make_client):
    ai = StubAI(ProviderResult(" Transport ", True, 1.23456, "Keep going!"))
    body = make_client(ai_client=ai).post(URL, json={"text": "Took the train"}).json()
    assert body["category"] == "transport"
    assert body["co2_saved_kg"] == 1.23


def test_long_tip_is_shortened(make_client):
    ai = StubAI(ProviderResult("waste", True, 0.1, "x" * 300))
    body = make_client(ai_client=ai).post(URL, json={"text": "Sorted my waste"}).json()
    assert len(body["tip"]) <= 200


# --- invalid input ----------------------------------------------------------

@pytest.mark.parametrize(
    "payload, issue",
    [
        ({"text": ""}, "too_short"),
        ({"text": "     "}, "too_short"),
        ({"text": "ab"}, "too_short"),
        ({"text": "a" * 501}, "too_long"),
        ({}, "missing"),
        ({"text": 123}, "invalid_type"),
        ({"text": None}, "invalid_type"),
        ({"text": "Cycled to work", "user": "me"}, "unknown_field"),
    ],
)
def test_validation_errors(make_client, payload, issue):
    error = assert_error(make_client(ai_mode="fake").post(URL, json=payload), 422, "VALIDATION_ERROR")
    assert issue in [d["issue"] for d in error["details"]]


def test_body_not_object(make_client):
    error = assert_error(make_client(ai_mode="fake").post(URL, json=["text"]), 422, "VALIDATION_ERROR")
    assert error["details"][0]["issue"] == "invalid_type"


def test_invalid_json(make_client):
    response = make_client(ai_mode="fake").post(
        URL, content=b'{"text": "broken', headers={"Content-Type": "application/json"}
    )
    assert_error(response, 400, "INVALID_JSON")


def test_unknown_path_and_wrong_method(make_client):
    client = make_client(ai_mode="fake")
    assert_error(client.get("/nothing-here"), 404, "NOT_FOUND")
    assert_error(client.get(URL), 405, "METHOD_NOT_ALLOWED")


# --- AI errors --------------------------------------------------------------

@pytest.mark.parametrize(
    "error, status, code",
    [
        (AIServiceError("API_KEY_INVALID secret-details"), 502, "AI_ERROR"),
        (AITimeoutError("read timeout after 20s"), 504, "AI_TIMEOUT"),
        (AIBadResponseError("not json"), 502, "AI_BAD_RESPONSE"),
    ],
)
def test_ai_errors_are_controlled(make_client, error, status, code):
    response = make_client(ai_client=StubAI(error=error)).post(URL, json={"text": "Cycled to work"})
    assert_error(response, status, code)
    # internal error text must never reach the client
    assert str(error) not in response.text


def test_gemini_mode_without_key_is_503(make_client):
    response = make_client(ai_mode="gemini", gemini_api_key=None).post(URL, json={"text": "Cycled to work"})
    assert_error(response, 503, "AI_NOT_CONFIGURED")


@pytest.mark.parametrize(
    "result",
    [
        ProviderResult("space travel", True, 1.0, "Tip"),
        ProviderResult("transport", "yes", 1.0, "Tip"),
        ProviderResult("transport", True, -5, "Tip"),
        ProviderResult("transport", True, 1000, "Tip"),
        ProviderResult("transport", True, "a lot", "Tip"),
        ProviderResult("transport", True, 1.0, "   "),
    ],
)
def test_invalid_ai_answer_is_502(make_client, result):
    response = make_client(ai_client=StubAI(result)).post(URL, json={"text": "Cycled to work"})
    assert_error(response, 502, "AI_BAD_RESPONSE")


def test_unexpected_error_hides_details(make_client):
    response = make_client(ai_client=StubAI(error=RuntimeError("db password=secret"))).post(
        URL, json={"text": "Cycled to work"}
    )
    assert_error(response, 500, "INTERNAL_ERROR")
    assert "secret" not in response.text
    assert "Traceback" not in response.text


@pytest.mark.parametrize(
    "text, category",
    [
        ("Cycled 5 km to university instead of taking the bus", "transport"),
        ("Sorted plastic bottles for recycling", "waste"),  # "recycling" must not match "cycl"
        ("Took a short shower", "water"),
        ("Turned off the lights", "energy"),
        ("Ate a vegetarian lunch", "food"),
        ("Watched a movie", "other"),
    ],
)
def test_fake_ai_categories(make_client, text, category):
    body = make_client(ai_mode="fake").post(URL, json={"text": text}).json()
    assert body["category"] == category


# --- TEST_SCENARIO (for the mandatory checks) ------------------------------------

def test_scenario_ai_error_is_controlled(make_client):
    response = make_client(ai_mode="fake", test_scenario="ai_error").post(URL, json={"text": "Cycled to work"})
    assert_error(response, 502, "AI_ERROR")
    assert "internal-host" not in response.text and "trace-id" not in response.text


def test_scenario_invalid_json_returns_broken_body(make_client):
    response = make_client(ai_mode="fake", test_scenario="invalid_json").post(URL, json={"text": "Cycled to work"})
    assert response.status_code == 200
    with pytest.raises(ValueError):
        response.json()


def test_scenario_invalid_json_still_validates_input(make_client):
    response = make_client(ai_mode="fake", test_scenario="invalid_json").post(URL, json={"text": ""})
    assert_error(response, 422, "VALIDATION_ERROR")


def test_scenario_none_is_default(make_client):
    response = make_client(ai_mode="fake").post(URL, json={"text": "Cycled to work"})
    assert response.status_code == 200


# --- optional distance_km (Phase 3 feature, Plan B step 1) -----------------------

def test_distance_is_optional(make_client):
    client = make_client(ai_mode="fake")
    for payload in ({"text": "Cycled to work"}, {"text": "Cycled to work", "distance_km": None}):
        response = client.post(URL, json=payload)
        assert response.status_code == 200
        assert set(response.json()) == {"category", "is_eco_action", "co2_saved_kg", "tip", "processing_time_ms", "source", "transport_mode"}


@pytest.mark.parametrize("distance", [5, 0.3, 200])
def test_valid_distance_accepted(make_client, distance):
    response = make_client(ai_mode="fake").post(URL, json={"text": "Cycled to work", "distance_km": distance})
    assert response.status_code == 200


@pytest.mark.parametrize(
    "distance, issue",
    [
        (0, "too_small"),
        (-1, "too_small"),
        (200.01, "too_large"),
        ("5", "invalid_type"),
        (True, "invalid_type"),
        ([5], "invalid_type"),
    ],
)
def test_distance_validation_errors(make_client, distance, issue):
    response = make_client(ai_mode="fake").post(URL, json={"text": "Cycled to work", "distance_km": distance})
    error = assert_error(response, 422, "VALIDATION_ERROR")
    assert {"field": "distance_km", "issue": issue} in error["details"]
    assert "Distance must be a number" in error["message"]


@pytest.mark.parametrize("raw", ["NaN", "Infinity", "-Infinity"])
def test_distance_not_finite(make_client, raw):
    response = make_client(ai_mode="fake").post(
        URL,
        content=f'{{"text": "Cycled to work", "distance_km": {raw}}}'.encode(),
        headers={"Content-Type": "application/json"},
    )
    error = assert_error(response, 422, "VALIDATION_ERROR")
    assert {"field": "distance_km", "issue": "invalid_type"} in error["details"]


# --- distance reaches the AI (Plan B step 2) ---------------------------------------

class RecordingStub:
    """Records what the service passes to the AI."""

    def __init__(self):
        self.calls = []

    def analyze(self, text, distance_km=None):
        self.calls.append((text, distance_km))
        return ProviderResult("transport", True, 0.3, "Tip")


def test_distance_reaches_ai(make_client):
    ai = RecordingStub()
    client = make_client(ai_client=ai)
    client.post(URL, json={"text": "Walked to uni", "distance_km": 2})
    client.post(URL, json={"text": "Walked to uni"})
    assert ai.calls == [("Walked to uni", 2.0), ("Walked to uni", None)]


def test_fake_ai_uses_distance_for_transport(make_client):
    client = make_client(ai_mode="fake")
    with_distance = client.post(URL, json={"text": "Walked to university", "distance_km": 10}).json()
    without = client.post(URL, json={"text": "Walked to university"}).json()
    shower = client.post(URL, json={"text": "Took a short shower", "distance_km": 10}).json()
    assert with_distance["co2_saved_kg"] == 1.5
    assert without["co2_saved_kg"] == 0.5
    assert shower["co2_saved_kg"] == 0.05  # distance ignored for non-transport


def test_invalid_distance_does_not_call_ai(make_client):
    class MustNotBeCalled:
        def analyze(self, text, distance_km=None):
            raise AssertionError("AI must not be called for invalid input")

    response = make_client(ai_client=MustNotBeCalled()).post(URL, json={"text": "Walked", "distance_km": -5})
    assert_error(response, 422, "VALIDATION_ERROR")


# --- the distance field is authoritative (fix after the Gemini test with "65 km" in the text) ------

@pytest.mark.parametrize(
    "field, used, ai_co2, expected",
    [
        (20, 65, 10.0, 3.08),    # AI used the text's 65 km -> rescaled to the field's 20 km
        (150, 65, 10.0, 23.08),  # rescaled up
        (20, 20, 3.0, 3.0),      # AI used the field -> unchanged
        (20, 20.1, 3.0, 3.0),    # within 1 % -> unchanged
        (20, None, 3.0, 3.0),    # AI reported no distance -> unchanged
        (20, 0, 0.05, 0.05),     # estimate does not depend on distance (e.g. shower) -> unchanged
        (20, -5, 3.0, 3.0),      # nonsense distance -> ignored
        (200, 1, 1.0, 100.0),    # rescaled value capped at CO2_MAX_KG
        (None, 65, 10.0, 10.0),  # no distance field -> AI value as before
    ],
)
def test_distance_field_overrides_ai_distance(make_client, field, used, ai_co2, expected):
    ai = StubAI(ProviderResult("transport", True, ai_co2, "Tip", distance_used_km=used))
    payload = {"text": "Cycled 65 km instead of driving"}
    if field is not None:
        payload["distance_km"] = field
    body = make_client(ai_client=ai).post(URL, json=payload).json()
    assert body["co2_saved_kg"] == expected


def test_rescaling_happens_before_range_check(make_client):
    # AI used 1000 km from the text (150 kg, over the 100 kg limit); the field says 10 km -> 1.5 kg, no 502
    ai = StubAI(ProviderResult("transport", True, 150.0, "Tip", distance_used_km=1000))
    response = make_client(ai_client=ai).post(URL, json={"text": "Drove 1000 km", "distance_km": 10})
    assert response.status_code == 200
    assert response.json()["co2_saved_kg"] == 1.5


def test_distance_used_is_not_in_response(make_client):
    ai = StubAI(ProviderResult("transport", True, 3.0, "Tip", distance_used_km=20))
    body = make_client(ai_client=ai).post(URL, json={"text": "Cycled", "distance_km": 20}).json()
    assert "distance_used_km" not in body

"""Tests for the Gemini client. No real network: httpx.MockTransport plays the Gemini API."""

import json

import httpx
import pytest

from app.domain.errors import (
    AIBadResponseError,
    AIBusyError,
    AINotConfiguredError,
    AIRateLimitedError,
    AIServiceError,
    AITimeoutError,
)
from app.infrastructure.providers.gemini import SYSTEM_PROMPT, GeminiProvider

KEY = "test-secret-key"


def gemini_answer(answer: dict | str) -> dict:
    text = answer if isinstance(answer, str) else json.dumps(answer)
    return {"candidates": [{"content": {"parts": [{"text": text}]}}]}


def make_client(handler, **kwargs) -> GeminiProvider:  # Gemini client with a mocked API
    kwargs.setdefault("sleep", lambda seconds: None)  # no real waiting in tests
    return GeminiProvider(KEY, "gemini-test", 5, transport=httpx.MockTransport(handler), **kwargs)


GOOD = {"category": "transport", "is_eco_action": True, "co2_saved_kg": 0.8, "tip": "Keep cycling!"}


def test_success_and_request_format():
    seen = {}

    def handler(request: httpx.Request) -> httpx.Response:
        seen["url"] = str(request.url)
        seen["headers"] = request.headers
        seen["body"] = json.loads(request.content)
        return httpx.Response(200, json=gemini_answer(GOOD))

    result = make_client(handler).analyze("Cycled to work")

    assert result.category == "transport" and result.co2_saved_kg == 0.8
    assert seen["url"].endswith("/models/gemini-test:generateContent")
    assert KEY not in seen["url"]  # key only in the header
    assert seen["headers"]["x-goog-api-key"] == KEY
    assert seen["body"]["contents"][0]["parts"][0]["text"] == "Cycled to work"
    assert seen["body"]["generationConfig"]["responseMimeType"] == "application/json"


def test_empty_key_not_configured():
    with pytest.raises(AINotConfiguredError):
        GeminiProvider("  ", "gemini-test", 5)


@pytest.mark.parametrize(
    "status, error",
    [(429, AIRateLimitedError), (400, AIServiceError), (403, AIServiceError), (500, AIServiceError)],
)
def test_http_errors(status, error):
    client = make_client(lambda request: httpx.Response(status, json={"error": {"message": "x"}}))
    with pytest.raises(error):
        client.analyze("Cycled to work")


def test_timeout():
    def handler(request):
        raise httpx.ReadTimeout("timed out", request=request)

    with pytest.raises(AITimeoutError):
        make_client(handler).analyze("Cycled to work")


def test_connection_error():
    def handler(request):
        raise httpx.ConnectError("no internet", request=request)

    with pytest.raises(AIServiceError):
        make_client(handler).analyze("Cycled to work")


@pytest.mark.parametrize(
    "body",
    [
        b"not json at all",
        json.dumps({"candidates": []}).encode(),
        json.dumps({"promptFeedback": {"blockReason": "SAFETY"}}).encode(),
        json.dumps(gemini_answer("this is not json")).encode(),
        json.dumps(gemini_answer({"category": "transport"})).encode(),  # missing fields
    ],
)
def test_bad_answers(body):
    client = make_client(lambda request: httpx.Response(200, content=body))
    with pytest.raises(AIBadResponseError):
        client.analyze("Cycled to work")


# --- Gemini overloaded (503): one retry ------------------------------------------------

BUSY = {"error": {"code": 503, "message": "This model is currently experiencing high demand."}}


def test_busy_then_success_retries_once():
    calls = []
    sleeps = []

    def handler(request):
        calls.append(1)
        if len(calls) == 1:
            return httpx.Response(503, json=BUSY)
        return httpx.Response(200, json=gemini_answer(GOOD))

    result = make_client(handler, sleep=sleeps.append).analyze("Cycled to work")
    assert result.category == "transport"
    assert len(calls) == 2
    assert sleeps == [1.0]


def test_busy_twice_gives_busy_error():
    calls = []

    def handler(request):
        calls.append(1)
        return httpx.Response(503, json=BUSY)

    with pytest.raises(AIBusyError):
        make_client(handler).analyze("Cycled to work")
    assert len(calls) == 2  # exactly one retry, not more


def test_no_retry_when_time_budget_is_used_up():
    calls = []
    now = [0.0]

    def handler(request):
        calls.append(1)
        now[0] += 4.0  # the 503 came after 4 s of the 5 s budget
        return httpx.Response(503, json=BUSY)

    with pytest.raises(AIBusyError):
        make_client(handler, clock=lambda: now[0]).analyze("Cycled to work")
    assert len(calls) == 1


def test_no_retry_on_other_errors():
    calls = []

    def handler(request):
        calls.append(1)
        return httpx.Response(500, json={})

    with pytest.raises(AIServiceError):
        make_client(handler).analyze("Cycled to work")
    assert len(calls) == 1


# --- whole endpoint with the Gemini client --------------------------------------------

def test_endpoint_with_gemini(make_client_fixture):
    gemini = make_client(lambda request: httpx.Response(200, json=gemini_answer(GOOD)))
    response = make_client_fixture(ai_client=gemini).post("/api/v1/analyze", json={"text": "Cycled to work"})
    assert response.status_code == 200
    assert response.json()["category"] == "transport"


def test_endpoint_gemini_bad_key_is_controlled(make_client_fixture):
    gemini = make_client(
        lambda request: httpx.Response(400, json={"error": {"message": "API key not valid: " + KEY}})
    )
    response = make_client_fixture(ai_client=gemini).post("/api/v1/analyze", json={"text": "Cycled to work"})
    assert response.status_code == 502
    assert response.json()["error"]["code"] == "AI_ERROR"
    assert KEY not in response.text and "API key" not in response.text


def test_endpoint_uses_gemini_when_key_set(make_client_fixture, monkeypatch):
    import app.api.dependencies

    created = {}

    class FakeGemini:
        def __init__(self, api_key, model, timeout_seconds):
            created.update(api_key=api_key, model=model, timeout=timeout_seconds)

        def analyze(self, text, distance_km=None):
            from app.domain.models import ProviderResult
            return ProviderResult("water", True, 0.1, "Nice")

    monkeypatch.setattr(app.api.dependencies, "GeminiProvider", FakeGemini)
    response = make_client_fixture(ai_mode="gemini", gemini_api_key="k123", gemini_model="m1").post(
        "/api/v1/analyze", json={"text": "Short shower"}
    )
    assert response.status_code == 200
    assert created == {"api_key": "k123", "model": "m1", "timeout": 20}


def test_endpoint_gemini_busy_is_503(make_client_fixture):
    gemini = make_client(lambda request: httpx.Response(503, json=BUSY))
    response = make_client_fixture(ai_client=gemini).post("/api/v1/analyze", json={"text": "Cycled to work"})
    assert response.status_code == 503
    assert response.json()["error"]["code"] == "AI_BUSY"
    assert "high demand" not in response.text


# --- distance in the Gemini request (Plan B step 3) --------------------------------------

def _capture_parts(distance_km):
    seen = {}

    def handler(request):
        seen["body"] = json.loads(request.content)
        return httpx.Response(200, json=gemini_answer(GOOD))

    make_client(handler).analyze("Cycled to work", distance_km=distance_km)
    return seen["body"]


def test_distance_sent_as_separate_part():
    parts = _capture_parts(5.0)["contents"][0]["parts"]
    assert parts[0]["text"] == "Cycled to work"  # user text unchanged, not mixed with the distance
    assert "5 km" in parts[1]["text"]


def test_no_distance_part_when_absent():
    parts = _capture_parts(None)["contents"][0]["parts"]
    assert parts == [{"text": "Cycled to work"}]


def test_system_prompt_mentions_distance():
    body = _capture_parts(2.5)
    assert "Distance of this action" in SYSTEM_PROMPT
    assert body["systemInstruction"]["parts"][0]["text"] == SYSTEM_PROMPT
    assert "2.5 km" in body["contents"][0]["parts"][1]["text"]


def test_distance_used_is_parsed_and_requested():
    seen = {}
    answer = dict(GOOD, distance_used_km=65)

    def handler(request):
        seen["body"] = json.loads(request.content)
        return httpx.Response(200, json=gemini_answer(answer))

    result = make_client(handler).analyze("Cycled 65 km", distance_km=20)
    assert result.distance_used_km == 65
    assert "distance_used_km" in seen["body"]["generationConfig"]["responseSchema"]["properties"]


def test_distance_used_is_optional_in_answer():
    result = make_client(lambda request: httpx.Response(200, json=gemini_answer(GOOD))).analyze("Cycled")
    assert result.distance_used_km is None


def test_transport_mode_requested_and_parsed():
    seen = {}
    answer = dict(GOOD, transport_mode="bicycle")

    def handler(request):
        seen["body"] = json.loads(request.content)
        return httpx.Response(200, json=gemini_answer(answer))

    result = make_client(handler).analyze("Cycled to work")
    assert result.transport_mode == "bicycle"
    schema = seen["body"]["generationConfig"]["responseSchema"]["properties"]["transport_mode"]
    assert "bicycle" in schema["enum"] and "none" in schema["enum"]


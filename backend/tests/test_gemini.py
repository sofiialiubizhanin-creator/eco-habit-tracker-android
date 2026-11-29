"""Tests for the Gemini client. No real network: httpx.MockTransport plays the Gemini API."""

import json

import httpx
import pytest

from app.ai.base import (
    AIBadResponseError,
    AINotConfiguredError,
    AIRateLimitedError,
    AIServiceError,
    AITimeoutError,
)
from app.ai.gemini import GeminiClient

KEY = "test-secret-key"


def gemini_answer(answer: dict | str) -> dict:
    text = answer if isinstance(answer, str) else json.dumps(answer)
    return {"candidates": [{"content": {"parts": [{"text": text}]}}]}


def make_client(handler) -> GeminiClient:  # Gemini client with a mocked API
    return GeminiClient(KEY, "gemini-test", 5, transport=httpx.MockTransport(handler))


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
        GeminiClient("  ", "gemini-test", 5)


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
    import app.main

    created = {}

    class FakeGemini:
        def __init__(self, api_key, model, timeout_seconds):
            created.update(api_key=api_key, model=model, timeout=timeout_seconds)

        def analyze(self, text):
            from app.ai.base import AIResult
            return AIResult("water", True, 0.1, "Nice")

    monkeypatch.setattr(app.main, "GeminiClient", FakeGemini)
    response = make_client_fixture(ai_mode="gemini", gemini_api_key="k123", gemini_model="m1").post(
        "/api/v1/analyze", json={"text": "Short shower"}
    )
    assert response.status_code == 200
    assert created == {"api_key": "k123", "model": "m1", "timeout": 20}

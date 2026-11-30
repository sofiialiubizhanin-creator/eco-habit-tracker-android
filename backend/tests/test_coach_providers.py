"""Coach providers: Gemini (via httpx.MockTransport, no network) and fallback."""

import json
import logging

import httpx
import pytest

from app.domain.coach import GoalStatus, WeeklyGoal
from app.domain.errors import AIBadResponseError, AIBusyError, AIServiceError, AITimeoutError
from app.infrastructure.providers.fallback import FALLBACK_COACH_SUMMARY, FallbackCoachProvider
from app.infrastructure.providers.gemini_coach import COACH_SCHEMA, COACH_TEMPERATURE, GeminiCoachProvider
from app.infrastructure.providers.mock_coach import MockCoachProvider
from app.services.coach_service import CoachService

UNMET = [GoalStatus(WeeklyGoal.save_water, 0, 3), GoalStatus(WeeklyGoal.cycle_or_walk_km, 12.5, 20)]
GOOD = {
    "suggestions": [{"goal": "save_water", "title": "Showers", "action": "Three short showers", "estimated_co2_kg": 0.9}],
    "summary": "Nearly there!",
}


def envelope(answer) -> dict:
    text = answer if isinstance(answer, str) else json.dumps(answer)
    return {"candidates": [{"content": {"parts": [{"text": text}]}}]}


def provider(handler) -> GeminiCoachProvider:
    return GeminiCoachProvider("test-key", "gemini-test", 5, transport=httpx.MockTransport(handler), sleep=lambda s: None)


def test_request_contains_only_numbers_language_and_settings():
    seen = {}

    def handler(request):
        seen["body"] = json.loads(request.content)
        seen["key"] = request.headers["x-goog-api-key"]
        return httpx.Response(200, json=envelope(GOOD))

    result = provider(handler).plan(UNMET, "uk")
    body = seen["body"]
    prompt = body["contents"][0]["parts"][0]["text"]
    assert "save_water" in prompt and "missing 3" in prompt and "missing 7.5" in prompt
    assert "Language: Ukrainian" in prompt
    assert body["generationConfig"]["temperature"] == COACH_TEMPERATURE == 0.4
    assert body["generationConfig"]["responseSchema"] == COACH_SCHEMA
    assert seen["key"] == "test-key"
    assert result.suggestions[0].goal == "save_water" and result.summary == "Nearly there!"


@pytest.mark.parametrize("answer", ["not json", {"summary": "no list"}, {"suggestions": "x", "summary": "s"}])
def test_bad_answers(answer):
    with pytest.raises(AIBadResponseError):
        provider(lambda r: httpx.Response(200, json=envelope(answer))).plan(UNMET, "en")


def test_busy_is_retried_once_then_succeeds():
    calls = []

    def handler(request):
        calls.append(1)
        return httpx.Response(503, json={}) if len(calls) == 1 else httpx.Response(200, json=envelope(GOOD))

    assert provider(handler).plan(UNMET, "en").suggestions
    assert len(calls) == 2


def test_timeout_is_domain_error():
    def handler(request):
        raise httpx.ReadTimeout("slow", request=request)

    with pytest.raises(AITimeoutError):
        provider(handler).plan(UNMET, "en")


@pytest.mark.parametrize("error", [AIServiceError("s"), AITimeoutError("t"), AIBusyError("b"), AIBadResponseError("p")])
def test_fallback_coach_on_any_provider_error(error, caplog):
    class Failing:
        def plan(self, unmet, language):
            raise error

    with caplog.at_level(logging.WARNING, logger="ecohabit"):
        result = FallbackCoachProvider(Failing(), MockCoachProvider()).plan(UNMET, "en")
    assert result.source == "fallback"
    assert result.summary == FALLBACK_COACH_SUMMARY["en"]
    assert [s.goal for s in result.suggestions] == ["save_water", "cycle_or_walk_km"]
    assert "using the fallback provider" in caplog.text


def test_service_with_gemini_provider():
    plan = CoachService(provider(lambda r: httpx.Response(200, json=envelope(GOOD)))).plan(
        [GoalStatus(g, 0, 1) if g is WeeklyGoal.save_water else GoalStatus(g, 5, 1) for g in WeeklyGoal], "en"
    )
    assert [s.goal for s in plan.suggestions] == [WeeklyGoal.save_water]

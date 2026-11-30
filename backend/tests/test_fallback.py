"""Unit tests of the fallback provider through the provider interface (no HTTP, no network)."""

import logging

import pytest

from app.domain.errors import (
    AIBadResponseError,
    AIBusyError,
    AINotConfiguredError,
    AIRateLimitedError,
    AIServiceError,
    AITimeoutError,
)
from app.domain.models import ProviderResult
from app.infrastructure.providers.fallback import FALLBACK_TIP, FallbackProvider
from app.infrastructure.providers.mock import MockProvider
from app.services.analysis_service import AnalysisService


class Stub:
    def __init__(self, result=None, error=None):
        self.result, self.error, self.calls = result, error, 0

    def analyze(self, text, distance_km=None):
        self.calls += 1
        if self.error:
            raise self.error
        return self.result


AI_ANSWER = ProviderResult("transport", True, 0.9, "Keep cycling!")


def test_primary_ok_fallback_not_used():
    fallback = Stub(ProviderResult("other", False, 0.0, "x"))
    result = FallbackProvider(Stub(AI_ANSWER), fallback).analyze("Cycled to work")
    assert result == AI_ANSWER and result.source == "ai"
    assert fallback.calls == 0


@pytest.mark.parametrize(
    "error",
    [AINotConfiguredError("k"), AIServiceError("s"), AITimeoutError("t"), AIBusyError("b"),
     AIRateLimitedError("r"), AIBadResponseError("p")],
)
def test_any_provider_error_uses_fallback(error, caplog):
    with caplog.at_level(logging.WARNING, logger="ecohabit"):
        result = FallbackProvider(Stub(error=error), MockProvider()).analyze("Walked to university", distance_km=10)
    assert result.source == "fallback"
    assert result.tip == FALLBACK_TIP
    assert (result.category, result.co2_saved_kg) == ("transport", 1.5)  # rule-based estimate with the distance
    assert "using the fallback provider" in caplog.text


def test_unexpected_errors_are_not_hidden():
    with pytest.raises(RuntimeError):
        FallbackProvider(Stub(error=RuntimeError("bug")), MockProvider()).analyze("Cycled")


def test_service_passes_source_through():
    analysis = AnalysisService(FallbackProvider(Stub(error=AITimeoutError("t")), MockProvider())).analyze("Cycled")
    assert analysis.source == "fallback"

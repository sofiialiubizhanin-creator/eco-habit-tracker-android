"""Both providers fulfil the same AnalysisProvider contract and are interchangeable for the service.

No network: Gemini is called through httpx.MockTransport.
"""

import json

import httpx
import pytest

from app.domain.errors import AIProviderError
from app.domain.models import Analysis, ProviderResult
from app.infrastructure.providers.gemini import GeminiProvider
from app.infrastructure.providers.mock import MockProvider
from app.infrastructure.providers.unavailable import FailingProvider, NotConfiguredProvider
from app.services.analysis_service import AnalysisService


def _gemini_answering(answer: dict) -> GeminiProvider:
    body = {"candidates": [{"content": {"parts": [{"text": json.dumps(answer)}]}}]}
    return GeminiProvider("test-key", "gemini-test", 5, transport=httpx.MockTransport(lambda r: httpx.Response(200, json=body)))


WORKING = {
    "mock": lambda: MockProvider(),
    "gemini": lambda: _gemini_answering(
        {"category": "transport", "is_eco_action": True, "co2_saved_kg": 0.5, "tip": "Keep cycling"}
    ),
}


@pytest.mark.parametrize("name", WORKING)
def test_provider_returns_provider_result(name):
    result = WORKING[name]().analyze("Cycled 5 km instead of the bus", distance_km=None)
    assert isinstance(result, ProviderResult)


@pytest.mark.parametrize("name", WORKING)
def test_service_works_with_any_provider(name):
    analysis = AnalysisService(WORKING[name]()).analyze("Cycled 5 km instead of the bus")
    assert isinstance(analysis, Analysis)
    assert analysis.category.value == "transport"


@pytest.mark.parametrize("provider", [NotConfiguredProvider(), FailingProvider()])
def test_unavailable_providers_raise_domain_errors(provider):
    with pytest.raises(AIProviderError):
        AnalysisService(provider).analyze("Cycled to work")

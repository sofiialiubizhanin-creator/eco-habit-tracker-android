"""Unit tests of the use case without HTTP and without network: AnalysisService + MockProvider / stub providers."""

import pytest

from app.infrastructure.providers.mock import MockProvider
from app.domain.errors import AIBadResponseError, AIBusyError, AIProviderError, AITimeoutError
from app.domain.models import Analysis, Category, ProviderResult, TransportMode
from app.services.analysis_service import AnalysisService


class StubProvider:
    """Returns a fixed result or raises a fixed error; records the calls."""

    def __init__(self, result: ProviderResult | None = None, error: Exception | None = None):
        self.result, self.error, self.calls = result, error, []

    def analyze(self, text, distance_km=None):
        self.calls.append((text, distance_km))
        if self.error:
            raise self.error
        return self.result


def test_returns_domain_analysis_with_mock_provider():
    analysis = AnalysisService(MockProvider()).analyze("Cycled to work", distance_km=10)
    assert isinstance(analysis, Analysis)  # a domain object, not an API schema
    assert analysis.category is Category.transport
    assert analysis.co2_saved_kg == 1.5
    assert analysis.processing_time_ms >= 0


def test_passes_text_and_distance_to_provider():
    provider = StubProvider(ProviderResult("water", True, 0.1, "Tip"))
    AnalysisService(provider).analyze("Short shower", distance_km=2.5)
    assert provider.calls == [("Short shower", 2.5)]


@pytest.mark.parametrize("error", [AITimeoutError("t"), AIBusyError("b")])
def test_provider_errors_are_domain_errors(error):
    with pytest.raises(type(error)) as raised:
        AnalysisService(StubProvider(error=error)).analyze("Cycled")
    assert isinstance(raised.value, AIProviderError)  # no HTTP status anywhere


@pytest.mark.parametrize(
    "result",
    [
        ProviderResult("space", True, 1.0, "Tip"),
        ProviderResult("transport", True, -1.0, "Tip"),
        ProviderResult("transport", True, 1.0, " "),
    ],
)
def test_bad_answer_raises_domain_error(result):
    with pytest.raises(AIBadResponseError):
        AnalysisService(StubProvider(result)).analyze("Cycled")


def test_distance_field_overrides_provider_distance():
    provider = StubProvider(ProviderResult("transport", True, 10.0, "Tip", distance_used_km=65))
    assert AnalysisService(provider).analyze("Cycled 65 km", distance_km=20).co2_saved_kg == 3.08


def test_non_eco_gets_zero_and_long_tip_is_shortened():
    provider = StubProvider(ProviderResult("other", False, 3.0, "x" * 300))
    analysis = AnalysisService(provider).analyze("Watched a movie")
    assert analysis.co2_saved_kg == 0.0
    assert len(analysis.tip) <= 200


@pytest.mark.parametrize(
    "category, raw, expected",
    [
        ("transport", "bicycle", TransportMode.bicycle),
        ("transport", " Public_Transport ", TransportMode.public_transport),
        ("transport", "none", None),
        ("transport", "scooter", None),  # unknown -> None, never an error
        ("transport", None, None),
        ("water", "bicycle", None),  # only for transport
    ],
)
def test_transport_mode_is_normalized(category, raw, expected):
    provider = StubProvider(ProviderResult(category, True, 0.5, "Tip", transport_mode=raw))
    assert AnalysisService(provider).analyze("text").transport_mode == expected


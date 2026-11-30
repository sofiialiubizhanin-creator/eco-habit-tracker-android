"""Interfaces of external dependencies. The service depends only on these, never on a concrete provider."""

from typing import Protocol

from app.domain.models import ProviderResult


class AnalysisProvider(Protocol):
    """An AI provider that analyzes an eco action.

    Implementations: GeminiClient (real AI), FakeAIClient (mock, no network), and the "unavailable" test providers.
    It may raise the AIProviderError subclasses from app.domain.errors.
    """

    def analyze(self, text: str, distance_km: float | None = None) -> ProviderResult: ...

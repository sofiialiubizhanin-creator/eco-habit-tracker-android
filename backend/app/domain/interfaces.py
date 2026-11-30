"""Interfaces of external dependencies. The service depends only on these, never on a concrete provider."""

from typing import Protocol

from app.domain.coach import CoachProviderResult, GoalStatus, Language
from app.domain.models import ProviderResult


class AnalysisProvider(Protocol):
    """An AI provider that analyzes an eco action.

    Implementations (app/infrastructure/providers/): GeminiProvider (the real AI), MockProvider (keyword rules,
    no network), NotConfiguredProvider and FailingProvider.
    It may raise the AIProviderError subclasses from app.domain.errors.
    """

    def analyze(self, text: str, distance_km: float | None = None) -> ProviderResult: ...


class CoachProvider(Protocol):
    """An AI provider that suggests actions for the unmet weekly goals (Phase 6, Weekly Eco Coach).

    Implementations (app/infrastructure/providers/): GeminiCoachProvider (the real AI), MockCoachProvider (templates,
    no network), NotConfiguredProvider, FailingProvider and FallbackCoachProvider.
    It receives only the unmet goals (sorted, furthest first) and may raise AIProviderError subclasses.
    """

    def plan(self, unmet: list[GoalStatus], language: Language) -> CoachProviderResult: ...


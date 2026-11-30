"""Providers used when the real AI can't or mustn't be called. No network. They implement both
AnalysisProvider and CoachProvider."""

from app.domain.errors import AINotConfiguredError, AIServiceError
from app.domain.coach import CoachProviderResult, GoalStatus, Language
from app.domain.models import ProviderResult


class NotConfiguredProvider:
    """AI_MODE=gemini without GEMINI_API_KEY: every call gives the domain error AINotConfigured (→ 503)."""

    def analyze(self, text: str, distance_km: float | None = None) -> ProviderResult:
        raise AINotConfiguredError("GEMINI_API_KEY is not set")

    def plan(self, unmet: list[GoalStatus], language: Language) -> CoachProviderResult:
        raise AINotConfiguredError("GEMINI_API_KEY is not set")


class FailingProvider:
    """TEST_SCENARIO=ai_error: simulates an AI failure whose internal details must not reach the client (→ 502)."""

    def analyze(self, text: str, distance_km: float | None = None) -> ProviderResult:
        raise AIServiceError("Simulated AI failure: internal-host=10.0.0.7, trace-id=abc123")

    def plan(self, unmet: list[GoalStatus], language: Language) -> CoachProviderResult:
        raise AIServiceError("Simulated AI failure: internal-host=10.0.0.7, trace-id=abc123")
